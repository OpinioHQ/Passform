package com.opinio.passform.guard;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;

import com.opinio.passform.domain.form.Form;
import com.opinio.passform.domain.form.FormStatus;
import com.opinio.passform.domain.form.FormVersion;
import com.opinio.passform.repository.FormRepository;
import com.opinio.passform.repository.FormVersionRepository;
import com.opinio.passform.repository.UserRepository;
import com.opinio.passform.service.StorageQuotaService;
import com.opinio.passform.support.GuardContextTest;
import com.opinio.passform.support.MemoryFileStorage;
import com.opinio.passform.support.GuardContextTest.MovableClock;
import com.opinio.passform.support.RawHttp;
import com.opinio.passform.support.RawHttp.Reply;
import com.opinio.passform.support.SampleForms;
import com.opinio.passform.support.TestData;

import jakarta.servlet.ServletContext;

// 요청 앞단 필터를 실제 Tomcat으로 시험한다(보안 감사 H-1·H-2). MockMvc는 Tomcat의 본문 읽기·multipart 처리·X-Forwarded-For 해석을 지나지 않는다.
// Caddy 뒤와 같게 server.forward-headers-strategy=native로 띄우고, 시험마다 다른 X-Forwarded-For 주소를 써서 횟수가 서로 섞이지 않게 한다.
// 문맥 설정(native, 동시 업로드 상한 60,000,000바이트)은 GuardContextTest에 있다.
class RequestGuardRealServerTest extends GuardContextTest {

	private static final Pattern TOKEN = Pattern.compile("XSRF-TOKEN=([^;]+)");

	private static final String BOUNDARY = "guard-test-boundary";

	private static final AtomicInteger NEXT_ADDRESS = new AtomicInteger(1);

	@Value("${local.server.port}")
	private int port;

	@Value("${passform.frontend-origin}")
	private String origin;

	@Autowired
	private MovableClock clock;

	@Autowired
	private UserRepository users;

	@Autowired
	private FormRepository forms;

	@Autowired
	private FormVersionRepository versions;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private MemoryFileStorage storage;

	@Autowired
	private StorageQuotaService quota;

	@Autowired
	private UploadConcurrencyFilter uploads;

	@Autowired
	private ServletContext servletContext;

	private final HttpClient client = HttpClient.newHttpClient();

	private String token;

	private UUID ownerId;

	@BeforeEach
	void setUp() throws Exception {
		storage.reset();
		HttpResponse<String> first = client.send(HttpRequest.newBuilder(uri("/me")).build(),
				HttpResponse.BodyHandlers.ofString());
		Matcher matcher = TOKEN.matcher(String.join(";", first.headers().allValues("Set-Cookie")));
		assertThat(matcher.find()).isTrue();
		token = matcher.group(1);
	}

	// 실제 서버 요청이라 행이 남는다. DB 전체 행 수를 세는 다른 시험에 영향을 주지 않게 지운다.
	@AfterEach
	void removeCommittedRows() {
		jdbc.update("delete from attachments");
		jdbc.update("delete from responses");
	}

	// 시험마다 처음 쓰는 주소다. 같은 문맥의 다른 시험이 남긴 횟수와 섞이지 않는다.
	private static String nextAddress() {
		int n = NEXT_ADDRESS.getAndIncrement();
		return "198.51." + (n / 250) + "." + (n % 250 + 1);
	}

	private URI uri(String path) {
		return URI.create("http://localhost:" + port + path);
	}

	private UUID openForm() {
		ownerId = users.save(TestData.newUser()).getId();
		Form form = forms.save(new Form(ownerId, SampleForms.unbranched(), TestData.NOW));
		form.moveTo(FormStatus.OPEN);
		form.recordPublishedVersion(1, UUID.randomUUID().toString(), null);
		forms.save(form);
		versions.save(new FormVersion(form.getId(), 1, SampleForms.unbranched(), TestData.NOW));
		jdbc.update("update forms set status = 'OPEN' where form_id = ?", form.getId());
		return form.getId();
	}

	private int responseRows(UUID formId) {
		return jdbc.queryForObject("select count(*) from responses where form_id = ?", Integer.class, formId);
	}

	private static String answers() {
		return "\"form_version\":1,\"consent_agreed\":true,\"answers\":[{\"question_id\":\"q1\",\"value\":\"1학년\"},"
				+ "{\"question_id\":\"q2\",\"value\":\"홍길동\"}]";
	}

	private HttpRequest.Builder submission(Object formId, String address) {
		return HttpRequest.newBuilder(uri("/forms/" + formId + "/responses"))
			.header("X-Forwarded-For", address)
			.header("Cookie", "XSRF-TOKEN=" + token)
			.header("X-XSRF-TOKEN", token);
	}

	private HttpResponse<String> submitJson(Object formId, String address) throws Exception {
		return client.send(submission(formId, address).header("Content-Type", "application/json")
			.POST(HttpRequest.BodyPublishers.ofString("{" + answers() + "}"))
			.build(), HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> submitMultipart(Object formId, String address, byte[] body) throws Exception {
		return client.send(submission(formId, address).header("Content-Type", "multipart/form-data; boundary=" + BOUNDARY)
			.POST(HttpRequest.BodyPublishers.ofByteArray(body))
			.build(), HttpResponse.BodyHandlers.ofString());
	}

	private static void part(ByteArrayOutputStream out, String header, byte[] content) throws IOException {
		out.write(("--" + BOUNDARY + "\r\n" + header + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
		out.write(content);
		out.write("\r\n".getBytes(StandardCharsets.UTF_8));
	}

	private static byte[] zip(int size) {
		byte[] bytes = new byte[size];
		bytes[0] = 0x50;
		bytes[1] = 0x4B;
		bytes[2] = 0x03;
		bytes[3] = 0x04;
		return bytes;
	}

	// files의 키는 문항 ID다. dataFilename이 있으면 브라우저처럼 data 부분을 파일 이름이 있는 Blob으로 보낸다.
	private static byte[] multipart(byte[] data, String dataFilename, Map<String, byte[]> files) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		String name = dataFilename == null ? "" : "; filename=\"" + dataFilename + "\"";
		part(out, "Content-Disposition: form-data; name=\"data\"" + name + "\r\nContent-Type: application/json", data);
		for (Map.Entry<String, byte[]> file : files.entrySet()) {
			part(out, "Content-Disposition: form-data; name=\"files\"; filename=\"a.zip\"\r\nContent-Type: application/zip",
					file.getValue());
			part(out, "Content-Disposition: form-data; name=\"file_question_ids\"", file.getKey().getBytes(StandardCharsets.UTF_8));
		}
		out.write(("--" + BOUNDARY + "--\r\n").getBytes(StandardCharsets.UTF_8));
		return out.toByteArray();
	}

	// 정확히 size바이트인 제출 JSON. 모르는 필드는 읽을 때 버려진다.
	private static byte[] paddedAnswers(int size) {
		String head = "{" + answers() + ",\"pad\":\"";
		String tail = "\"}";
		int padding = size - head.getBytes(StandardCharsets.UTF_8).length - tail.length();
		return (head + "x".repeat(padding) + tail).getBytes(StandardCharsets.UTF_8);
	}

	private Map<String, String> guardedHeaders(String address, String contentType) {
		Map<String, String> headers = new LinkedHashMap<>();
		headers.put("X-Forwarded-For", address);
		headers.put("Origin", origin);
		headers.put("Content-Type", contentType);
		headers.put("Cookie", "XSRF-TOKEN=" + token);
		headers.put("X-XSRF-TOKEN", token);
		return headers;
	}

	private static String multipartType() {
		return "multipart/form-data; boundary=" + BOUNDARY;
	}

	private static void assertCors(Reply reply, String origin) {
		assertThat(reply.header("Access-Control-Allow-Origin")).isEqualTo(origin);
		assertThat(reply.header("Access-Control-Allow-Credentials")).isEqualTo("true");
	}

	private long tempFiles() throws IOException {
		Path temp = ((java.io.File) servletContext.getAttribute(ServletContext.TEMPDIR)).toPath();
		try (Stream<Path> files = Files.walk(temp)) {
			return files.filter(Files::isRegularFile).count();
		}
	}

	// 머리만 보낸 요청에 서버가 waitMillis 안에 답하지 않으면 본문을 기다리는 중이다(거부하지 않았다).
	private boolean awaitsBody(String method, String path, Map<String, String> headers, long declaredLength,
			int waitMillis) throws IOException {
		try (Socket socket = new Socket("localhost", port)) {
			socket.setSoTimeout(waitMillis);
			StringBuilder head = new StringBuilder(method + " " + path + " HTTP/1.1\r\nHost: localhost\r\n");
			headers.forEach((name, value) -> head.append(name).append(": ").append(value).append("\r\n"));
			head.append("Content-Length: ").append(declaredLength).append("\r\n\r\n");
			OutputStream out = socket.getOutputStream();
			out.write(head.toString().getBytes(StandardCharsets.ISO_8859_1));
			out.flush();
			try {
				socket.getInputStream().read();
				return false;
			}
			catch (SocketTimeoutException e) {
				return true;
			}
		}
	}

	private void awaitInFlight(long expected) throws InterruptedException {
		long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
		while (uploads.inFlightBytes() != expected && System.nanoTime() < deadline) {
			Thread.sleep(20);
		}
		assertThat(uploads.inFlightBytes()).isEqualTo(expected);
	}

	// ── 응답 제출 횟수 제한 ──

	@Test
	void 같은_IP와_같은_폼의_61번째_제출은_429와_Retry_After이고_응답_파일_사용량이_그대로다() throws Exception {
		UUID formId = openForm();
		String address = nextAddress();
		for (int i = 0; i < 60; i++) {
			assertThat(submitJson(formId, address).statusCode()).as("%d번째", i + 1).isEqualTo(201);
		}
		long usedBefore = quota.usedBytes(ownerId);

		HttpResponse<String> limited = submitMultipart(formId, address,
				multipart(("{" + answers() + "}").getBytes(StandardCharsets.UTF_8), null, Map.of("q5", zip(1000))));

		assertThat(limited.statusCode()).isEqualTo(429);
		assertThat(limited.body()).isEqualTo("{\"error\":\"too_many_requests\"}");
		long retryAfter = Long.parseLong(limited.headers().firstValue("Retry-After").orElseThrow());
		assertThat(retryAfter).isBetween(1L, 60L);
		assertThat(responseRows(formId)).isEqualTo(60);
		assertThat(storage.putCount()).isZero();
		assertThat(quota.usedBytes(ownerId)).isEqualTo(usedBefore);

		// 다른 IP는 통과한다. 1분이 지나면 같은 IP도 다시 통과한다.
		assertThat(submitJson(formId, nextAddress()).statusCode()).isEqualTo(201);
		clock.advance(Duration.ofSeconds(60));
		assertThat(submitJson(formId, address).statusCode()).isEqualTo(201);
	}

	@Test
	void 같은_IP가_서로_다른_폼_6개에_50건씩_보내면_301번째부터_429다() throws Exception {
		String address = nextAddress();
		for (int form = 0; form < 6; form++) {
			UUID formId = UUID.randomUUID();
			for (int i = 0; i < 50; i++) {
				assertThat(submitJson(formId, address).statusCode()).isEqualTo(404);
			}
		}

		assertThat(submitJson(UUID.randomUUID(), address).statusCode()).isEqualTo(429);
		assertThat(submitJson(UUID.randomUUID(), nextAddress()).statusCode()).isEqualTo(404);
	}

	@Test
	void CSRF_헤더_없는_요청과_429로_거부한_요청은_세지_않는다() throws Exception {
		String address = nextAddress();
		UUID formId = UUID.randomUUID();
		for (int i = 0; i < 100; i++) {
			HttpResponse<String> noHeader = client.send(HttpRequest.newBuilder(uri("/forms/" + formId + "/responses"))
				.header("X-Forwarded-For", address)
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString("{" + answers() + "}"))
				.build(), HttpResponse.BodyHandlers.ofString());
			assertThat(noHeader.statusCode()).isEqualTo(403);
		}
		for (int i = 0; i < 60; i++) {
			assertThat(submitJson(formId, address).statusCode()).as("%d번째", i + 1).isEqualTo(404);
		}
		for (int i = 0; i < 240; i++) {
			assertThat(submitJson(formId, address).statusCode()).isEqualTo(429);
		}

		// 센 것은 60건뿐이라 IP 전체 300건에 닿지 않았다.
		assertThat(submitJson(UUID.randomUUID(), address).statusCode()).isEqualTo(404);
	}

	@Test
	void forward_headers_native인_서버에서_X_Forwarded_For가_다르면_다른_IP로_센다() throws Exception {
		UUID formId = UUID.randomUUID();
		for (int i = 0; i < 60; i++) {
			assertThat(submitJson(formId, "203.0.113.1").statusCode()).isEqualTo(404);
		}

		assertThat(submitJson(formId, "203.0.113.1").statusCode()).isEqualTo(429);
		assertThat(submitJson(formId, "203.0.113.2").statusCode()).isEqualTo(404);
	}

	@Test
	void IPv6는_같은_64비트_앞부분을_한_IP로_센다() throws Exception {
		UUID formId = UUID.randomUUID();
		for (int i = 0; i < 60; i++) {
			assertThat(submitJson(formId, "2001:db8:1:2::" + Integer.toHexString(i + 1)).statusCode()).isEqualTo(404);
		}

		assertThat(submitJson(formId, "2001:db8:1:2:ffff:ffff:ffff:ffff").statusCode()).isEqualTo(429);
		assertThat(submitJson(formId, "2001:db8:1:3::1").statusCode()).isEqualTo(404);
	}

	// ── 요청 크기 한도 ──

	@Test
	void _100MB를_넘는_multipart_제출과_수정은_본문을_받기_전에_413_file_too_large다() throws Exception {
		UUID formId = openForm();
		long files = tempFiles();
		for (String[] target : new String[][] { { "POST", "/forms/" + formId + "/responses" },
				{ "PATCH", "/me/responses/" + UUID.randomUUID() } }) {
			Reply reply = RawHttp.send(port, target[0], target[1], guardedHeaders(nextAddress(), multipartType()),
					RequestSizeFilter.RESPONSE_UPLOAD_BYTES + 1, null);

			assertThat(reply.status()).as(target[1]).isEqualTo(413);
			assertThat(reply.body()).isEqualTo("{\"error\":\"file_too_large\"}");
			assertCors(reply, origin);
		}
		assertThat(responseRows(formId)).isZero();
		assertThat(storage.putCount()).isZero();
		assertThat(tempFiles()).isEqualTo(files);
	}

	@Test
	void Content_Length_없는_multipart_제출은_본문을_읽기_전에_413_file_too_large다() throws Exception {
		Reply reply = RawHttp.send(port, "POST", "/forms/" + openForm() + "/responses",
				guardedHeaders(nextAddress(), multipartType()), null, null);

		assertThat(reply.status()).isEqualTo(413);
		assertThat(reply.body()).isEqualTo("{\"error\":\"file_too_large\"}");
	}

	@Test
	void 서로_다른_두_문항에_각_25MB는_통과하고_끝나면_동시_업로드_합계에서_빠진다() throws Exception {
		UUID formId = openForm();

		HttpResponse<String> response = submitMultipart(formId, nextAddress(), multipart(
				("{" + answers() + "}").getBytes(StandardCharsets.UTF_8), null,
				new LinkedHashMap<>(Map.of("q4", zip(25_000_000), "q5", zip(25_000_000)))));

		assertThat(response.statusCode()).isEqualTo(201);
		assertThat(storage.objectCount()).isEqualTo(2);
		awaitInFlight(0);
	}

	@Test
	void 공개_JSON_제출의_2MB를_넘는_본문은_Content_Length가_있든_없든_413_request_too_large다() throws Exception {
		UUID formId = openForm();
		byte[] tooLarge = paddedAnswers(2_000_001);

		Reply declared = RawHttp.send(port, "POST", "/forms/" + formId + "/responses",
				guardedHeaders(nextAddress(), "application/json"), (long) tooLarge.length, null);
		Reply chunked = RawHttp.send(port, "POST", "/forms/" + formId + "/responses",
				guardedHeaders(nextAddress(), "application/json"), null, tooLarge);

		for (Reply reply : List.of(declared, chunked)) {
			assertThat(reply.status()).isEqualTo(413);
			assertThat(reply.body()).isEqualTo("{\"error\":\"request_too_large\"}");
			assertCors(reply, origin);
		}
		assertThat(responseRows(formId)).isZero();

		// 2,000,000바이트는 크기 때문에 거부되지 않는다.
		HttpResponse<String> atLimit = client.send(submission(formId, nextAddress())
			.header("Content-Type", "application/json")
			.POST(HttpRequest.BodyPublishers.ofByteArray(paddedAnswers(2_000_000)))
			.build(), HttpResponse.BodyHandlers.ofString());
		assertThat(atLimit.statusCode()).isEqualTo(201);
	}

	@Test
	void multipart_제출의_data_부분이_2MB를_넘으면_413_request_too_large다() throws Exception {
		UUID formId = openForm();
		byte[] data = paddedAnswers(2_000_001);

		for (String filename : new String[] { "blob", null }) {
			HttpResponse<String> response = submitMultipart(formId, nextAddress(),
					multipart(data, filename, Map.of("q5", zip(1000))));

			assertThat(response.statusCode()).as("data 파일 이름 %s", filename).isEqualTo(413);
			assertThat(response.body()).isEqualTo("{\"error\":\"request_too_large\"}");
		}
		assertThat(responseRows(formId)).isZero();
		assertThat(storage.putCount()).isZero();

		HttpResponse<String> atLimit = submitMultipart(formId, nextAddress(),
				multipart(paddedAnswers(2_000_000), "blob", Map.of("q5", zip(1000))));
		assertThat(atLimit.statusCode()).isEqualTo(201);
	}

	@Test
	void 응답_제출_수정이_아닌_경로의_multipart는_2MB_한도이고_제작자_첨부는_한도를_바꾸지_않는다() throws Exception {
		Reply analyze = RawHttp.send(port, "POST", "/forms/" + UUID.randomUUID() + "/analyze",
				guardedHeaders(nextAddress(), multipartType()), 2_000_001L, null);

		assertThat(analyze.status()).isEqualTo(413);
		assertThat(analyze.body()).isEqualTo("{\"error\":\"request_too_large\"}");

		// 제작자 첨부는 크기 필터가 거부하지 않는다. 로그인 없는 요청이라 보안 필터가 403으로 막는다(토큰 쿠키 없음).
		Map<String, String> creator = guardedHeaders(nextAddress(), multipartType());
		creator.remove("Cookie");
		for (String path : List.of("/forms/" + UUID.randomUUID() + "/attachments",
				"/forms/" + UUID.randomUUID() + "/questions/q1/attachments")) {
			assertThat(RawHttp.send(port, "POST", path, creator, 200_000_000L, null).status()).as(path).isEqualTo(403);
		}
	}

	// ── 동시 업로드 상한 ──

	@Test
	void 받는_중인_합계가_상한을_넘게_되는_요청은_503이고_앞선_요청이_끝나면_다시_받는다() throws Exception {
		UUID formId = openForm();
		String path = "/forms/" + formId + "/responses";
		Map<String, String> headers = guardedHeaders(nextAddress(), multipartType());
		long held = 50_000_000L;
		long before = uploads.inFlightBytes();
		try (Socket first = new Socket("localhost", port)) {
			StringBuilder head = new StringBuilder("POST " + path + " HTTP/1.1\r\nHost: localhost\r\n");
			headers.forEach((name, value) -> head.append(name).append(": ").append(value).append("\r\n"));
			head.append("Content-Length: ").append(held).append("\r\n\r\n");
			first.getOutputStream().write(head.toString().getBytes(StandardCharsets.ISO_8859_1));
			first.getOutputStream().write(("--" + BOUNDARY + "\r\n").getBytes(StandardCharsets.ISO_8859_1));
			first.getOutputStream().flush();
			awaitInFlight(before + held);

			Reply rejected = RawHttp.send(port, "POST", path, guardedHeaders(nextAddress(), multipartType()), 20_000_000L, null);

			assertThat(rejected.status()).isEqualTo(503);
			assertThat(rejected.body()).isEqualTo("{\"error\":\"storage_unavailable\"}");
			assertCors(rejected, origin);
		}
		// 첫 요청이 중단되었다. 합계에서 빠지고 같은 크기의 요청을 다시 받는다(본문을 기다린다).
		awaitInFlight(before);
		assertThat(awaitsBody("POST", path, guardedHeaders(nextAddress(), multipartType()), 20_000_000L, 1_000)).isTrue();
		awaitInFlight(before);
		assertThat(responseRows(formId)).isZero();
	}

	// ── CSRF 헤더 없는 multipart ──

	@Test
	void CSRF_헤더_없는_multipart는_경로와_관계없이_본문을_읽기_전에_403이고_임시_파일이_생기지_않는다() throws Exception {
		long files = tempFiles();
		List<String[]> targets = new ArrayList<>(List.of(new String[] { "POST", "/forms/" + UUID.randomUUID() + "/responses" },
				new String[] { "POST", "/forms/" + UUID.randomUUID() + "/attachments" },
				new String[] { "POST", "/forms/" + UUID.randomUUID() + "/questions/q1/attachments" },
				new String[] { "PATCH", "/me/responses/" + UUID.randomUUID() },
				new String[] { "POST", "/no-such-path-" + UUID.randomUUID() }));
		for (String[] target : targets) {
			Map<String, String> headers = guardedHeaders(nextAddress(), multipartType());
			headers.remove("X-XSRF-TOKEN");

			Reply reply = RawHttp.send(port, target[0], target[1], headers, 50_000_000L, null);

			assertThat(reply.status()).as(target[1]).isEqualTo(403);
			assertThat(reply.body()).isEmpty();
			assertCors(reply, origin);
		}
		assertThat(tempFiles()).isEqualTo(files);
	}

	@Test
	void 허용한_출처의_429에도_CORS_헤더가_있다() throws Exception {
		String address = nextAddress();
		UUID formId = UUID.randomUUID();
		for (int i = 0; i < 60; i++) {
			assertThat(submitJson(formId, address).statusCode()).isEqualTo(404);
		}

		Reply reply = RawHttp.send(port, "POST", "/forms/" + formId + "/responses",
				guardedHeaders(address, "application/json"), 2L, "{}".getBytes(StandardCharsets.UTF_8));

		assertThat(reply.status()).isEqualTo(429);
		assertThat(reply.header("Retry-After")).isNotNull();
		assertCors(reply, origin);

		// 허용하지 않은 출처에는 붙이지 않는다.
		Map<String, String> other = guardedHeaders(address, "application/json");
		other.put("Origin", "https://evil.example");
		Reply foreign = RawHttp.send(port, "POST", "/forms/" + formId + "/responses", other, 2L,
				"{}".getBytes(StandardCharsets.UTF_8));
		assertThat(foreign.status()).isEqualTo(429);
		assertThat(foreign.header("Access-Control-Allow-Origin")).isNull();
	}

}

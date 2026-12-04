package com.opinio.passform.guard;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.opinio.passform.mail.ReminderMailer;
import com.opinio.passform.service.TrialCleanupService;
import com.opinio.passform.support.DatabaseTest;
import com.opinio.passform.support.GuardContextTest;
import com.opinio.passform.support.GuardContextTest.MovableClock;

// 로그인 없는 체험 시작의 IP 횟수 제한(SPEC 4절, AC96): 같은 IP마다 1분 5회, 하루 20회. 넘으면 429 too_many_requests.
// 등록된 필터가 실제 Tomcat에서 도는지는 실제 HTTP로, 하루 창은 필터만 직접 불러(체험 20개를 만들지 않고) 본다.
// TrialApiTest와 같은 문맥이다(같은 속성·시계·모의 메일). 이 문맥에서는 MockMvc csrf()를 쓰지 않는다.
@TestPropertySource(properties = { "passform.guest-trial.enabled=true", "spring.datasource.hikari.maximum-pool-size=4" })
@Import(GuardContextTest.Clocks.class)
class TrialStartRateLimitRealServerTest extends DatabaseTest {

	private static final Pattern TOKEN = Pattern.compile("XSRF-TOKEN=([^;]+)");

	@MockitoBean
	private ReminderMailer mailer;

	@Value("${local.server.port}")
	private int port;

	@Autowired
	private MovableClock clock;

	@Autowired
	private TrialStartRateLimitFilter filter;

	@Autowired
	private TrialCleanupService cleanup;

	private final HttpClient client = HttpClient.newHttpClient();

	@AfterEach
	void cleanUp() {
		clock.advance(Duration.ofHours(25));
		cleanup.run();
	}

	private String token() throws Exception {
		HttpResponse<Void> first = client.send(
				HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/health")).GET().build(),
				HttpResponse.BodyHandlers.discarding());
		String cookie = first.headers()
			.allValues("Set-Cookie")
			.stream()
			.filter(value -> value.startsWith("XSRF-TOKEN="))
			.findFirst()
			.orElseThrow();
		Matcher matcher = TOKEN.matcher(cookie);
		assertThat(matcher.find()).isTrue();
		return matcher.group(1);
	}

	private HttpResponse<String> start(String token) throws Exception {
		return client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/trial"))
			.header("Cookie", "XSRF-TOKEN=" + token)
			.header("X-XSRF-TOKEN", token)
			.POST(HttpRequest.BodyPublishers.noBody())
			.build(), HttpResponse.BodyHandlers.ofString());
	}

	@Test
	void 같은_IP의_6번째_체험_시작은_1분_안에는_429다() throws Exception {
		String token = token();
		for (int i = 0; i < 5; i++) {
			assertThat(start(token).statusCode()).isEqualTo(201);
		}

		HttpResponse<String> rejected = start(token);
		assertThat(rejected.statusCode()).isEqualTo(429);
		assertThat(rejected.body()).contains("\"error\":\"too_many_requests\"");
		assertThat(rejected.headers().firstValue("Retry-After")).isPresent();

		clock.advance(Duration.ofMinutes(1));
		assertThat(start(token).statusCode()).isEqualTo(201);
	}

	// 헤더 없이 _csrf 요청 파라미터로 보낸다. csrf.spa()는 이때 XOR로 가린 토큰을 받는다(SpaCsrfTokenRequestHandler).
	private HttpResponse<String> startWithParameter(String token) throws Exception {
		return client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/trial?_csrf=" + xored(token)))
			.header("Cookie", "XSRF-TOKEN=" + token)
			.POST(HttpRequest.BodyPublishers.noBody())
			.build(), HttpResponse.BodyHandlers.ofString());
	}

	// XorCsrfTokenRequestAttributeHandler와 같은 형식: 무작위 바이트 + (무작위 XOR 토큰)을 URL용 Base64로.
	private static String xored(String token) {
		byte[] tokenBytes = token.getBytes(StandardCharsets.UTF_8);
		byte[] random = new byte[tokenBytes.length];
		new SecureRandom().nextBytes(random);
		byte[] combined = new byte[tokenBytes.length * 2];
		for (int i = 0; i < tokenBytes.length; i++) {
			combined[i] = random[i];
			combined[tokenBytes.length + i] = (byte) (random[i] ^ tokenBytes[i]);
		}
		return Base64.getUrlEncoder().encodeToString(combined);
	}

	// 검토(PR #207): 헤더가 있을 때만 세면 _csrf 파라미터로 한도를 건너뛸 수 있었다.
	@Test
	void 헤더_없이_csrf_파라미터로_보내도_6번째_체험_시작은_429다() throws Exception {
		String token = token();
		for (int i = 0; i < 5; i++) {
			assertThat(startWithParameter(token).statusCode()).isEqualTo(201);
		}

		HttpResponse<String> rejected = startWithParameter(token);
		assertThat(rejected.statusCode()).isEqualTo(429);
		assertThat(rejected.body()).contains("\"error\":\"too_many_requests\"");
	}

	@Test
	void 헤더_없는_요청도_하루_21번째는_429다() throws Exception {
		int passed = 0;
		for (int i = 0; i < 20; i++) {
			if (i > 0 && i % 5 == 0) {
				clock.advance(Duration.ofMinutes(1));
			}
			passed += sendWithParameter("10.32.0.1") == 200 ? 1 : 0;
		}
		clock.advance(Duration.ofMinutes(1));

		assertThat(passed).isEqualTo(20);
		assertThat(sendWithParameter("10.32.0.1")).isEqualTo(429);
	}

	private int sendWithParameter(String address) throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/trial");
		request.setRemoteAddr(address);
		request.addParameter("_csrf", "t");
		MockHttpServletResponse response = new MockHttpServletResponse();
		filter.doFilter(request, response, new MockFilterChain());
		return response.getStatus();
	}

	@Test
	void 같은_IP의_하루_21번째_체험_시작은_429다() throws Exception {
		int passed = 0;
		for (int i = 0; i < 20; i++) {
			if (i > 0 && i % 5 == 0) {
				clock.advance(Duration.ofMinutes(1));
			}
			passed += send("10.31.0.1") == 200 ? 1 : 0;
		}
		clock.advance(Duration.ofMinutes(1));

		assertThat(passed).isEqualTo(20);
		assertThat(send("10.31.0.1")).isEqualTo(429);
		assertThat(send("10.31.0.2")).isEqualTo(200);
	}

	// 필터만 부른다. 통과하면 뒤 체인(MockFilterChain)이 200을 둔다.
	private int send(String address) throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/trial");
		request.setRemoteAddr(address);
		request.addHeader("X-XSRF-TOKEN", "t");
		MockHttpServletResponse response = new MockHttpServletResponse();
		filter.doFilter(request, response, new MockFilterChain());
		return response.getStatus();
	}

}

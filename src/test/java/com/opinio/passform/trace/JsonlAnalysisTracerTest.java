package com.opinio.passform.trace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.opinio.passform.domain.error.ErrorCode;
import com.opinio.passform.service.analysis.AnalysisTracer.TraceRecord;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

// #182: 추적 기록 파일 쓰기. 꺼짐·한 줄·동시 쓰기·쓰기 실패·가명 키·버전 정보.
class JsonlAnalysisTracerTest {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneOffset.UTC);

	private static final TraceVersions VERSIONS = new TraceVersions("abc1234", "2", Map.of("parse_query.md", "0123456789ab"),
			"ba9876543210", Map.of("parse_query", "모델"));

	private static final UUID USER = UUID.fromString("00000000-0000-0000-0000-0000000000a1");

	@TempDir
	Path dir;

	private static ObjectNode body(String marker) {
		ObjectNode body = JSON.createObjectNode();
		body.put("request_id", marker);
		body.putNull("user");
		body.putNull("versions");
		body.putNull("error");
		return body;
	}

	private List<String> lines(Path file) throws IOException {
		return Files.readAllLines(file, StandardCharsets.UTF_8);
	}

	@Test
	void 꺼져_있으면_파일을_만들지_않는다() {
		Path file = dir.resolve("logs/trace.jsonl");
		JsonlAnalysisTracer tracer = new JsonlAnalysisTracer(false, file.toString(), "secret", "abc1234", CLOCK);

		tracer.write(new TraceRecord(USER, body("r1"), null));

		assertThat(tracer.enabled()).isFalse();
		assertThat(Files.exists(file)).isFalse();
		assertThat(Files.exists(file.getParent())).isFalse();
	}

	@Test
	void 켜면_폴더를_만들고_한_줄_JSON을_이어_쓴다() throws IOException {
		Path file = dir.resolve("logs/trace.jsonl");
		JsonlAnalysisTracer tracer = new JsonlAnalysisTracer(true, file, "secret", CLOCK, VERSIONS);

		tracer.write(new TraceRecord(USER, body("r1"), null));
		tracer.write(new TraceRecord(USER, body("r2"), ErrorCode.LLM_UNAVAILABLE));

		String raw = Files.readString(file, StandardCharsets.UTF_8);
		assertThat(raw).endsWith("\n");
		List<String> lines = lines(file);
		assertThat(lines).hasSize(2);
		JsonNode first = JSON.readTree(lines.get(0));
		assertThat(first.path("request_id").asString()).isEqualTo("r1");
		assertThat(first.path("user").asString()).matches("u_[0-9a-f]{12}");
		assertThat(first.path("versions").path("commit").asString()).isEqualTo("abc1234");
		assertThat(first.path("versions").path("prompt_version").asString()).isEqualTo("2");
		assertThat(first.path("versions").path("prompts").path("parse_query.md").asString()).isEqualTo("0123456789ab");
		assertThat(first.path("versions").path("rag").asString()).isEqualTo("ba9876543210");
		assertThat(first.path("versions").path("models").path("parse_query").asString()).isEqualTo("모델");
		assertThat(first.path("error").isNull()).isTrue();
		JsonNode second = JSON.readTree(lines.get(1));
		assertThat(second.path("error").path("code").asString()).isEqualTo("llm_unavailable");
		assertThat(second.path("error").has("http_status")).as("HTTP 상태는 advice에서만 정한다").isFalse();
		assertThat(second.path("error").size()).as("메시지·스택은 넣지 않는다").isEqualTo(1);
		assertThat(raw).doesNotContain(USER.toString());
		assertThat(tracer.now()).isEqualTo(CLOCK.instant());
	}

	@Test
	void 동시에_써도_줄이_섞이지_않는다() throws Exception {
		Path file = dir.resolve("trace.jsonl");
		JsonlAnalysisTracer tracer = new JsonlAnalysisTracer(true, file, "secret", CLOCK, VERSIONS);
		String padding = "가".repeat(20_000);
		int threads = 16;
		int perThread = 40;
		ExecutorService pool = Executors.newFixedThreadPool(threads);
		CountDownLatch start = new CountDownLatch(1);
		List<Future<?>> futures = new ArrayList<>();
		for (int thread = 0; thread < threads; thread++) {
			int id = thread;
			futures.add(pool.submit(() -> {
				start.await();
				for (int index = 0; index < perThread; index++) {
					ObjectNode body = body(id + "-" + index);
					body.put("padding", padding);
					tracer.write(new TraceRecord(USER, body, null));
				}
				return null;
			}));
		}
		start.countDown();
		for (Future<?> future : futures) {
			future.get(60, TimeUnit.SECONDS);
		}
		pool.shutdown();

		List<String> lines = lines(file);
		assertThat(lines).hasSize(threads * perThread);
		Set<String> ids = new HashSet<>();
		for (String line : lines) {
			JsonNode node = JSON.readTree(line);
			assertThat(node.path("padding").asString()).isEqualTo(padding);
			ids.add(node.path("request_id").asString());
		}
		assertThat(ids).hasSize(threads * perThread);
	}

	@Test
	void 쓰기에_실패해도_예외를_밖으로_내지_않는다() throws IOException {
		Path directory = Files.createDirectories(dir.resolve("trace.jsonl"));
		JsonlAnalysisTracer tracer = new JsonlAnalysisTracer(true, directory, "secret", CLOCK, VERSIONS);

		assertThatCode(() -> tracer.write(new TraceRecord(USER, body("r1"), null))).doesNotThrowAnyException();
		assertThat(Files.isDirectory(directory)).isTrue();
	}

	@Test
	void 가명_키는_같은_사용자에_같은_값_다른_사용자에_다른_값이다() {
		JsonlAnalysisTracer tracer = new JsonlAnalysisTracer(true, dir.resolve("t.jsonl"), "secret", CLOCK, VERSIONS);
		JsonlAnalysisTracer otherSecret = new JsonlAnalysisTracer(true, dir.resolve("t.jsonl"), "other", CLOCK, VERSIONS);
		UUID other = UUID.fromString("00000000-0000-0000-0000-0000000000b2");

		assertThat(tracer.pseudonym(USER)).isEqualTo(tracer.pseudonym(USER)).matches("u_[0-9a-f]{12}");
		assertThat(tracer.pseudonym(USER)).isNotEqualTo(tracer.pseudonym(other));
		assertThat(tracer.pseudonym(USER)).isNotEqualTo(otherSecret.pseudonym(USER));
		assertThat(tracer.pseudonym(USER)).doesNotContain(USER.toString().substring(0, 8));
	}

	@Test
	void 비밀값이_없으면_사용자는_null이고_나머지는_기록한다() throws IOException {
		Path file = dir.resolve("trace.jsonl");
		JsonlAnalysisTracer tracer = new JsonlAnalysisTracer(true, file, " ", CLOCK, VERSIONS);

		tracer.write(new TraceRecord(USER, body("r1"), null));

		JsonNode line = JSON.readTree(lines(file).get(0));
		assertThat(line.path("user").isNull()).isTrue();
		assertThat(line.path("request_id").asString()).isEqualTo("r1");
		assertThat(line.path("versions").path("commit").asString()).isEqualTo("abc1234");
	}

	@Test
	void 버전_정보는_프롬프트_파일마다_해시와_prompt_version을_낸다() {
		TraceVersions versions = TraceVersions.load("abc1234");

		assertThat(versions.commit()).isEqualTo("abc1234");
		assertThat(versions.promptVersion()).isEqualTo("2");
		assertThat(versions.prompts()).containsKeys("parse_query.md", "match_conditions.md", "classify_themes.md",
				"summarize.md");
		assertThat(versions.prompts().values()).allMatch(hash -> hash.matches("[0-9a-f]{12}"));
		assertThat(versions.rag()).matches("[0-9a-f]{12}");
		assertThat(versions.models()).containsKeys("parse_query", "match_conditions", "classify_themes", "summarize",
				"embedding");
	}

	@Test
	void 해시는_줄바꿈과_무관하게_같은_내용에_같은_값이다() {
		assertThat(TraceVersions.shortHash("가\r\n나\r\n".getBytes(StandardCharsets.UTF_8)))
			.isEqualTo(TraceVersions.shortHash("가\n나\n".getBytes(StandardCharsets.UTF_8)))
			.isNotEqualTo(TraceVersions.shortHash("가\n다\n".getBytes(StandardCharsets.UTF_8)));
	}

	@Test
	void 커밋_설정이_없으면_git에_묻고_안_되면_unknown이다() {
		assertThat(TraceVersions.load("").commit()).matches("[0-9a-f]{7,40}|unknown");
	}

}

package com.opinio.passform.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import com.opinio.passform.domain.error.DomainException;
import com.opinio.passform.domain.form.Form;
import com.opinio.passform.domain.form.FormVersion;
import com.opinio.passform.domain.form.FormVersionId;
import com.opinio.passform.repository.FormRepository;
import com.opinio.passform.repository.FormVersionRepository;
import com.opinio.passform.repository.ResponseRepository;
import com.opinio.passform.service.analysis.AnalysisService;
import com.opinio.passform.service.analysis.AnalysisService.AnalyzeCommand;
import com.opinio.passform.service.analysis.RequestContextSchema;
import com.opinio.passform.service.analysis.SummaryService;
import com.opinio.passform.trace.JsonlAnalysisTracer;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// #182: 요청 안의 LLM·임베딩 호출을 추적 기록에 모은다. 임베딩 토큰은 prompt_tokens·total_tokens에서 읽는다(D9).
// 로컬 스텁 서버만 부른다. 실제 OpenAI는 부르지 않는다.
class LlmCallLogTest {

	private static final String KEY = "test-only-placeholder";

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final AtomicInteger status = new AtomicInteger(200);

	private HttpServer server;

	@TempDir
	Path dir;

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		server.createContext("/responses", exchange -> send(exchange, """
				{"output":[{"type":"message","content":[{"type":"output_text","text":"{\\"conditions\\":[],\\"operation\\":\\"count\\"}"}]}],"usage":{"input_tokens":11,"output_tokens":7,"total_tokens":18}}
				"""));
		server.createContext("/embeddings", exchange -> send(exchange,
				"{\"data\":[{\"index\":0,\"embedding\":[1,0]}],\"usage\":{\"prompt_tokens\":5,\"total_tokens\":5}}"));
		server.start();
	}

	@AfterEach
	void stopServer() {
		server.stop(0);
		LlmCallLog.close();
	}

	private void send(HttpExchange exchange, String reply) throws IOException {
		exchange.getRequestBody().readAllBytes();
		byte[] bytes = reply.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.sendResponseHeaders(status.get(), bytes.length);
		exchange.getResponseBody().write(bytes);
		exchange.close();
	}

	private String baseUrl() {
		return "http://127.0.0.1:" + server.getAddress().getPort();
	}

	@Test
	void 임베딩_토큰은_prompt_tokens로_읽고_출력_토큰은_0이다() {
		LlmCallLog.open();

		new OpenAiClient(KEY, baseUrl()).embed("theme_evidence", List.of("가"));

		List<LlmCallLog.Call> calls = LlmCallLog.close();
		assertThat(calls).containsExactly(
				new LlmCallLog.Call("theme_evidence", "text-embedding-3-small", calls.get(0).elapsedMs(), 5, 0, 5, null));
	}

	@Test
	void 응답_API_토큰은_input_output_total을_읽는다() {
		LlmCallLog.open();

		new OpenAiClient(KEY, baseUrl())
			.respond(new LlmRequest("summarize_theme", "gpt-6.1-terra", "지시", "입력", "summary_text", Map.of(), null));
		new OpenAiQueryParser(KEY, baseUrl()).parse("몇 명?", null);

		List<LlmCallLog.Call> calls = LlmCallLog.close();
		assertThat(calls).extracting(LlmCallLog.Call::purpose).containsExactly("summarize_theme", "parse_query");
		assertThat(calls).allSatisfy(call -> {
			assertThat(call.inputTokens()).isEqualTo(11);
			assertThat(call.outputTokens()).isEqualTo(7);
			assertThat(call.totalTokens()).isEqualTo(18);
			assertThat(call.error()).isNull();
		});
	}

	@Test
	void 실패한_호출은_예외_클래스_이름을_남긴다() {
		status.set(500);
		LlmCallLog.open();

		assertThatThrownBy(() -> new OpenAiQueryParser(KEY, baseUrl()).parse("몇 명?", null))
			.isInstanceOf(DomainException.class);
		assertThatThrownBy(() -> new OpenAiClient(null, baseUrl()).embed("topic_evidence", List.of("가")))
			.isInstanceOf(DomainException.class);

		List<LlmCallLog.Call> calls = LlmCallLog.close();
		assertThat(calls).hasSize(2);
		assertThat(calls.get(0).error()).isNotBlank().doesNotContain(KEY);
		assertThat(calls.get(0).inputTokens()).isNull();
		assertThat(calls.get(1).error()).isEqualTo("not_configured");
	}

	@Test
	void 열린_수집이_없으면_보고를_버린다() {
		new OpenAiClient(KEY, baseUrl()).embed("theme_evidence", List.of("가"));

		assertThat(LlmCallLog.close()).isEmpty();
	}

	@Test
	void 분석_요청의_추적_기록에_그_요청의_LLM_호출이_들어간다() throws IOException {
		UUID owner = UUID.randomUUID();
		UUID formId = UUID.randomUUID();
		Map<String, Object> definition = Map.of("sections",
				List.of(Map.of("section_id", "s1", "questions", List.of(Map.of("question_id", "q1", "question_note", "학과",
						"question_type", "dropdown", "options", List.of("소프트웨어학과"))))));
		Form form = new Form(owner, definition, Instant.EPOCH);
		ReflectionTestUtils.setField(form, "id", formId);
		ReflectionTestUtils.setField(form, "definitionVersion", 1);
		FormRepository forms = mock(FormRepository.class);
		when(forms.findById(formId)).thenReturn(Optional.of(form));
		FormVersionRepository versions = mock(FormVersionRepository.class);
		when(versions.findById(any(FormVersionId.class)))
			.thenReturn(Optional.of(new FormVersion(formId, 1, definition, Instant.EPOCH)));
		ResponseRepository responses = mock(ResponseRepository.class);
		when(responses.findSubmittedNotDeletedByFormId(formId)).thenReturn(List.of());
		ConditionMatcher matcher = mock(ConditionMatcher.class);
		when(matcher.match(anyList(), anyList())).thenReturn(List.of());
		AnalysisService service = new AnalysisService(forms, versions, responses, new OpenAiQueryParser(KEY, baseUrl()),
				matcher, new RequestContextSchema(), mock(SummaryService.class));
		Path file = dir.resolve("trace.jsonl");
		service.setTracer(new JsonlAnalysisTracer(true, file.toString(), "", "abc1234",
				Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneOffset.UTC)));

		service.analyze(new AnalyzeCommand(owner, formId.toString(), "{\"query\":\"전체 몇 명?\"}"));

		List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
		assertThat(lines).hasSize(1);
		JsonNode line = JSON.readTree(lines.get(0));
		assertThat(line.path("user").isNull()).isTrue();
		JsonNode call = line.path("llm_calls").get(0);
		assertThat(line.path("llm_calls").size()).isEqualTo(1);
		assertThat(call.path("purpose").asString()).isEqualTo("parse_query");
		assertThat(call.path("model").asString()).isEqualTo("gpt-6.1-terra");
		assertThat(call.path("input_tokens").asInt()).isEqualTo(11);
		assertThat(call.path("output_tokens").asInt()).isEqualTo(7);
		assertThat(call.path("total_tokens").asInt()).isEqualTo(18);
		assertThat(call.path("elapsed_ms").isNumber()).isTrue();
		assertThat(call.path("error").isNull()).isTrue();
		assertThat(lines.get(0)).doesNotContain(KEY, "Bearer");
		// 요청이 끝나면 수집을 닫는다.
		assertThat(LlmCallLog.close()).isEmpty();
	}

}

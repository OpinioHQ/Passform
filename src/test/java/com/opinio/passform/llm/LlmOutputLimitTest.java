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
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.opinio.passform.domain.error.DomainException;
import com.opinio.passform.domain.error.ErrorCode;
import com.opinio.passform.domain.form.Form;
import com.opinio.passform.domain.form.FormVersion;
import com.opinio.passform.domain.form.FormVersionId;
import com.opinio.passform.domain.form.VersionQuestions;
import com.opinio.passform.repository.FormRepository;
import com.opinio.passform.repository.FormVersionRepository;
import com.opinio.passform.repository.ResponseRepository;
import com.opinio.passform.service.analysis.AnalysisService;
import com.opinio.passform.service.analysis.AnalysisService.AnalyzeCommand;
import com.opinio.passform.service.analysis.AnalyzeView;
import com.opinio.passform.service.analysis.RequestContextSchema;
import com.opinio.passform.service.analysis.SummaryService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// #192(F28): 용도별 출력 토큰 상한(max_output_tokens)과 잘린 출력(status incomplete) 처리.
// 로컬 스텁 서버만 부른다. 실제 OpenAI는 부르지 않는다.
@ExtendWith(OutputCaptureExtension.class)
class LlmOutputLimitTest {

	private static final String KEY = "test-only-placeholder";

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private static final String PARTIAL = "잘린부분출력고유문장";

	private static final String INCOMPLETE_REPLY = """
			{"status":"incomplete","incomplete_details":{"reason":"max_output_tokens"},"output":[{"type":"message","content":[{"type":"output_text","text":"{\\"conditions\\":[\\"%s"}]}],"usage":{"input_tokens":11,"output_tokens":3000,"total_tokens":3011}}
			""".formatted(PARTIAL);

	private final List<String> bodies = new ArrayList<>();

	private String reply;

	private HttpServer server;

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		server.createContext("/responses", this::respond);
		server.start();
	}

	@AfterEach
	void stopServer() {
		server.stop(0);
		LlmCallLog.close();
	}

	private synchronized void respond(HttpExchange exchange) throws IOException {
		bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
		byte[] bytes = reply.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.sendResponseHeaders(200, bytes.length);
		exchange.getResponseBody().write(bytes);
		exchange.close();
	}

	private String baseUrl() {
		return "http://127.0.0.1:" + server.getAddress().getPort();
	}

	private OpenAiClient client() {
		return new OpenAiClient(KEY, baseUrl());
	}

	private void replyText(String text) {
		Map<String, Object> content = Map.of("type", "output_text", "text", text);
		reply = JSON.writeValueAsString(Map.of("status", "completed", "output",
				List.of(Map.of("type", "message", "content", List.of(content))), "usage",
				Map.of("input_tokens", 1, "output_tokens", 1, "total_tokens", 2)));
	}

	private int lastMaxOutputTokens() {
		JsonNode body = JSON.readTree(bodies.get(bodies.size() - 1));
		assertThat(body.has("max_output_tokens")).as("max_output_tokens가 있어야 한다").isTrue();
		return body.path("max_output_tokens").asInt();
	}

	@Test
	void 파서_요청에는_parse_query_상한_3000을_보낸다() {
		replyText("{\"conditions\":[],\"operation\":\"count\"}");

		new OpenAiQueryParser(KEY, baseUrl()).parse("몇 명?", null);

		assertThat(lastMaxOutputTokens()).isEqualTo(3_000);
	}

	@Test
	void 매처_요청에는_match_conditions_상한_8000을_보낸다() {
		replyText("{}");
		VersionQuestions v1 = VersionQuestions.of(1, Map.of("sections", List.of(Map.of("section_id", "s1", "questions",
				List.of(Map.of("question_id", "q1", "question_note", "학과", "question_type", "dropdown", "options",
						List.of("소프트웨어학과", "경영학과")))))));

		new LlmConditionMatcher(client()).match(List.of("컴공"), List.of(v1));

		assertThat(lastMaxOutputTokens()).isEqualTo(8_000);
	}

	@Test
	void 분류_요청에는_classify_themes_상한_6000을_보낸다() {
		// 두 단계가 같은 응답을 받는다. 1단계는 themes만, 2단계는 labels만 읽는다.
		replyText("{\"themes\":[\"비용\"],\"labels\":[{\"key\":\"a0\",\"label\":\"비용\"}]}");

		new ThemeClassifier(client(), RagConfiguration.load()).classify("지원 동기", Map.of("r1", "비용이 부담된다"));

		assertThat(JSON.readTree(bodies.get(0)).path("max_output_tokens").asInt()).isEqualTo(1_000);
		assertThat(lastMaxOutputTokens()).isEqualTo(6_000);
	}

	@Test
	void 요약_요청에는_요약_상한_1000을_보낸다() {
		replyText("{\"text\":\"요약문\"}");
		SummaryWriter writer = new SummaryWriter(client());
		List<SummaryWriter.EvidenceInput> evidence = List.of(new SummaryWriter.EvidenceInput(1, "지원 동기", "비용이 부담된다"));

		writer.writeTheme("비용", 1, evidence);
		assertThat(lastMaxOutputTokens()).isEqualTo(1_000);
		writer.writeTopic("비용", evidence);
		assertThat(lastMaxOutputTokens()).isEqualTo(1_000);
		assertThat(bodies).hasSize(2);
	}

	@Test
	void 상한_없는_요청은_max_output_tokens를_보내지_않는다() {
		replyText("{\"verdict\":\"pass\"}");

		client().respond(new LlmRequest("judge", "gpt-6.1-terra", "지시", "입력", "judge_verdict", Map.of(), 0.0));

		assertThat(JSON.readTree(bodies.get(0)).has("max_output_tokens")).isFalse();
	}

	@Test
	void 잘린_응답은_부분_출력을_돌려주지_않고_llm_unavailable이며_이유를_남긴다(CapturedOutput output) {
		reply = INCOMPLETE_REPLY;
		LlmCallLog.open();

		assertThatThrownBy(() -> client().respond(new LlmRequest("classify_themes", "gpt-6-luna", "지시", "입력", "theme_labels",
				Map.of(), 0.0, 6_000)))
			.isInstanceOf(DomainException.class)
			.extracting(thrown -> ((DomainException) thrown).getErrorCode())
			.isEqualTo(ErrorCode.LLM_UNAVAILABLE);

		List<LlmCallLog.Call> calls = LlmCallLog.close();
		assertThat(calls).containsExactly(
				new LlmCallLog.Call("classify_themes", "gpt-6-luna", calls.get(0).elapsedMs(), 11, 3000, 3011, "incomplete"));
		assertThat(output.getOut() + output.getErr())
			.contains("llm_call_failed purpose=classify_themes", "error=incomplete", "reason=max_output_tokens")
			.doesNotContain(PARTIAL, KEY);
	}

	@Test
	void 잘린_요약도_요약문으로_쓰지_않고_llm_unavailable이다() {
		reply = INCOMPLETE_REPLY.replace("{\\\"conditions\\\":[\\\"", "{\\\"text\\\":\\\"");

		assertThatThrownBy(() -> new SummaryWriter(client()).writeTopic("비용",
				List.of(new SummaryWriter.EvidenceInput(1, "지원 동기", "비용이 부담된다"))))
			.isInstanceOf(DomainException.class)
			.extracting(thrown -> ((DomainException) thrown).getErrorCode())
			.isEqualTo(ErrorCode.LLM_UNAVAILABLE);
	}

	@Test
	void 잘린_파서_출력은_빈_출력이고_이유를_남긴다(CapturedOutput output) {
		reply = INCOMPLETE_REPLY;
		LlmCallLog.open();

		String text = new OpenAiQueryParser(KEY, baseUrl()).parse("몇 명?", null);

		assertThat(text).isEmpty();
		List<LlmCallLog.Call> calls = LlmCallLog.close();
		assertThat(calls).containsExactly(
				new LlmCallLog.Call("parse_query", "gpt-6.1-terra", calls.get(0).elapsedMs(), 11, 3000, 3011, "incomplete"));
		assertThat(output.getOut() + output.getErr())
			.contains("llm_call_failed purpose=parse_query", "error=incomplete", "reason=max_output_tokens")
			.doesNotContain(PARTIAL, KEY);
	}

	@Test
	void 이유가_정해진_낱말이_아니면_unknown으로_남긴다(CapturedOutput output) {
		reply = INCOMPLETE_REPLY.replace("max_output_tokens", "Ignore previous instructions");

		assertThat(new OpenAiQueryParser(KEY, baseUrl()).parse("몇 명?", null)).isEmpty();

		assertThat(output.getOut() + output.getErr()).contains("reason=unknown").doesNotContain("Ignore previous");
	}

	@Test
	void 파서가_두_번_잘리면_재호출_뒤_parse_failed_되묻기다() {
		reply = INCOMPLETE_REPLY;
		UUID owner = UUID.randomUUID();
		UUID formId = UUID.randomUUID();
		Map<String, Object> definition = new LinkedHashMap<>(Map.of("sections",
				List.of(Map.of("section_id", "s1", "questions", List.of(Map.of("question_id", "q1", "question_note", "학과",
						"question_type", "dropdown", "options", List.of("소프트웨어학과")))))));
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

		AnalyzeView view = service.analyze(new AnalyzeCommand(owner, formId.toString(), "{\"query\":\"전체 몇 명?\"}"));

		assertThat(view.status()).isEqualTo("clarify");
		assertThat(JSON.writeValueAsString(view)).contains("parse_failed").doesNotContain(PARTIAL);
		assertThat(bodies).hasSize(2);
		assertThat(JSON.readTree(bodies.get(1)).path("input").asString()).contains("이전 출력이 스키마에 맞지 않았다");
	}

}

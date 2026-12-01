package com.opinio.passform.service.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import com.opinio.passform.domain.error.DomainException;
import com.opinio.passform.domain.error.ErrorCode;
import com.opinio.passform.domain.form.Form;
import com.opinio.passform.domain.form.FormVersion;
import com.opinio.passform.domain.form.FormVersionId;
import com.opinio.passform.domain.response.Response;
import com.opinio.passform.llm.ConditionMatcher;
import com.opinio.passform.llm.QueryParser;
import com.opinio.passform.repository.FormRepository;
import com.opinio.passform.repository.FormVersionRepository;
import com.opinio.passform.repository.ResponseRepository;
import com.opinio.passform.service.analysis.AnalysisService.AnalyzeCommand;
import com.opinio.passform.support.TestData;
import com.opinio.passform.trace.JsonlAnalysisTracer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// #192(F28): 질문은 500자(String.length())까지 받는다. 넘으면 빈 질문과 같은 invalid_context이고 파서를 부르지 않는다.
class AnalysisQueryLimitTest {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private static final UUID OWNER = UUID.randomUUID();

	private static final UUID FORM_ID = UUID.randomUUID();

	private final QueryParser parser = mock(QueryParser.class);

	@TempDir
	Path dir;

	private AnalysisService service() {
		Map<String, Object> definition = Map.of("settings", Map.of("ai_summary", Map.of("enabled", false)), "sections",
				List.of(Map.of("section_id", "s1", "questions", List.of(Map.of("question_id", "q1", "question_note", "학과",
						"question_type", "dropdown", "options", List.of("소프트웨어학과", "경영학과"))))));
		FormVersionRepository versions = mock(FormVersionRepository.class);
		when(versions.findById(new FormVersionId(FORM_ID, 1)))
			.thenReturn(Optional.of(new FormVersion(FORM_ID, 1, definition, Instant.EPOCH)));
		Response response = TestData.submitted(FORM_ID, OWNER, 1, TestData.NOW);
		ReflectionTestUtils.setField(response, "id", UUID.randomUUID());
		Form form = new Form(OWNER, definition, Instant.EPOCH);
		ReflectionTestUtils.setField(form, "id", FORM_ID);
		ReflectionTestUtils.setField(form, "definitionVersion", 1);
		FormRepository forms = mock(FormRepository.class);
		when(forms.findById(FORM_ID)).thenReturn(Optional.of(form));
		ResponseRepository responses = mock(ResponseRepository.class);
		when(responses.findSubmittedNotDeletedByFormId(FORM_ID)).thenReturn(List.of(response));
		// 매처는 빈 결과를 돌려준다. 이 시험은 상한 판정만 보고 매칭 결과는 보지 않는다.
		ConditionMatcher matcher = mock(ConditionMatcher.class);
		when(matcher.match(anyList(), anyList())).thenReturn(List.of());
		return new AnalysisService(forms, versions, responses, parser, matcher, new RequestContextSchema(),
				mock(SummaryService.class));
	}

	private static AnalyzeCommand ask(String query) {
		return new AnalyzeCommand(OWNER, FORM_ID.toString(), JSON.writeValueAsString(Map.of("query", query)));
	}

	private static void assertInvalidContext(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
		assertThatThrownBy(call).isInstanceOf(DomainException.class)
			.extracting(thrown -> ((DomainException) thrown).getErrorCode())
			.isEqualTo(ErrorCode.INVALID_CONTEXT);
	}

	@Test
	void 질문_500자는_파서로_보낸다() {
		when(parser.parse(anyString(), nullable(String.class))).thenReturn("{\"conditions\":[],\"operation\":\"count\"}");
		String query = "가".repeat(AnalysisService.MAX_QUERY_CHARS);

		AnalyzeView view = service().analyze(ask(query));

		assertThat(query).hasSize(500);
		assertThat(view.status()).isIn("ok", "clarify");
		verify(parser, times(1)).parse(query, null);
	}

	@Test
	void 질문_501자는_파서를_부르지_않고_invalid_context다() {
		assertInvalidContext(() -> service().analyze(ask("가".repeat(501))));

		verify(parser, never()).parse(anyString(), nullable(String.class));
	}

	@Test
	void 글자_수는_String_length로_센다() {
		// 이모지 한 개는 length 2다. 250개는 500이라 통과, 250개와 한 글자는 501이라 거른다.
		when(parser.parse(anyString(), nullable(String.class))).thenReturn("{\"conditions\":[],\"operation\":\"count\"}");
		String emoji = "😀";

		assertThat(service().analyze(ask(emoji.repeat(250))).status()).isIn("ok", "clarify");
		assertInvalidContext(() -> service().analyze(ask(emoji.repeat(250) + "가")));
		verify(parser, times(1)).parse(anyString(), nullable(String.class));
	}

	@Test
	void 빈_질문은_그대로_invalid_context다() {
		assertInvalidContext(() -> service().analyze(ask("")));
		assertInvalidContext(() -> service().analyze(ask("   ")));

		verify(parser, never()).parse(anyString(), nullable(String.class));
	}

	@Test
	void 추적_기록에는_invalid_context와_본문_글자_수만_남고_질문_원문은_없다() throws IOException {
		Path file = dir.resolve("logs/trace.jsonl");
		Clock clock = Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneOffset.UTC);
		AnalysisService service = service();
		service.setTracer(new JsonlAnalysisTracer(true, file.toString(), "trace-test-secret", "abc1234", clock));
		String query = "긴질문고유문장".repeat(80);

		assertInvalidContext(() -> service.analyze(ask(query)));

		List<String> lines = Files.readAllLines(file);
		assertThat(lines).hasSize(1);
		JsonNode line = JSON.readTree(lines.get(0));
		assertThat(line.path("error").path("code").asString()).isEqualTo("invalid_context");
		assertThat(line.path("input").path("kind").asString()).isEqualTo("invalid");
		assertThat(line.path("input").path("body_chars").asInt()).isGreaterThan(500);
		assertThat(lines.get(0)).doesNotContain("긴질문고유문장");
		verify(parser, never()).parse(anyString(), nullable(String.class));
	}

}

package com.opinio.passform.service.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import com.opinio.passform.domain.analysis.ConditionMatch;
import com.opinio.passform.domain.analysis.ContactMasker;
import com.opinio.passform.domain.analysis.MatchKind;
import com.opinio.passform.domain.analysis.ResponseStatus;
import com.opinio.passform.domain.error.DomainException;
import com.opinio.passform.domain.error.ErrorCode;
import com.opinio.passform.domain.form.Form;
import com.opinio.passform.domain.form.FormVersion;
import com.opinio.passform.domain.form.FormVersionId;
import com.opinio.passform.domain.response.Answer;
import com.opinio.passform.domain.response.Response;
import com.opinio.passform.llm.ConditionMatcher;
import com.opinio.passform.llm.EmbeddingClient;
import com.opinio.passform.llm.LlmClient;
import com.opinio.passform.llm.LlmRequest;
import com.opinio.passform.llm.QueryParser;
import com.opinio.passform.llm.RagConfiguration;
import com.opinio.passform.llm.SummaryWriter;
import com.opinio.passform.llm.ThemeClassifier;
import com.opinio.passform.repository.FormRepository;
import com.opinio.passform.repository.FormVersionRepository;
import com.opinio.passform.repository.ResponseRepository;
import com.opinio.passform.service.analysis.AnalysisService.AnalyzeCommand;
import com.opinio.passform.trace.JsonlAnalysisTracer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// #182: 분석 요청마다 추적 기록 한 줄. 시드 data/seed/forms/form_summary.json을 저장소 모의 객체에 올리고
// 파서·매처·LLM만 모의 객체로 바꾼다. 응답자가 쓴 글·실제 사용자 식별자가 줄에 없는지 실제 문자열로 본다.
class AnalysisTraceTest {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private static final Path SEED = Path.of("data/seed/forms/form_summary.json");

	private static final UUID OWNER = UUID.fromString("00000000-0000-0000-0000-00000000aaaa");

	private static final UUID FORM_ID = UUID.fromString("00000000-0000-0000-0000-00000000f182");

	private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneOffset.UTC);

	private static final String WRITER_TEXT = "추적시험 요약문 고유문장";

	@TempDir
	Path dir;

	private Path file;

	private final QueryParser parser = mock(QueryParser.class);

	private final ConditionMatcher matcher = mock(ConditionMatcher.class);

	// 시드 응답의 글 답(단답·장문)과 그 가린 꼴. 줄에 하나도 없어야 한다.
	private final List<String> answerTexts = new ArrayList<>();

	private final FakeLlm llm = new FakeLlm();

	private AnalysisService service;

	@BeforeEach
	void setUp() throws IOException {
		file = dir.resolve("logs/trace.jsonl");
		service = seededService();
		service.setTracer(new JsonlAnalysisTracer(true, file.toString(), "trace-test-secret", "abc1234", CLOCK));
	}

	/** 요약 LLM 경계. 분류는 모두 같은 라벨, 임베딩은 질의 (1, 0)·답 0.9, 요약문은 고유 문장이다. */
	private static final class FakeLlm implements LlmClient, EmbeddingClient {

		@Override
		public String respond(LlmRequest request) {
			if ("select_themes".equals(request.purpose())) {
				return JSON.writeValueAsString(Map.of("themes", List.of("행사 경험")));
			}
			if ("classify_themes".equals(request.purpose())) {
				String input = request.input();
				JsonNode answers = JSON.readTree(input.substring(input.indexOf("<answers>") + 9, input.indexOf("</answers>")));
				List<Map<String, String>> labels = new ArrayList<>();
				answers.forEach(item -> labels.add(Map.of("key", item.path("key").asString(), "label", "행사 경험")));
				return JSON.writeValueAsString(Map.of("labels", labels));
			}
			return JSON.writeValueAsString(Map.of("text", WRITER_TEXT));
		}

		@Override
		public List<double[]> embed(String purpose, List<String> texts) {
			List<double[]> vectors = new ArrayList<>();
			for (int index = 0; index < texts.size(); index++) {
				vectors.add(index == 0 ? new double[] { 1, 0 } : new double[] { 0.9, Math.sqrt(1 - 0.81) });
			}
			return vectors;
		}

	}

	@SuppressWarnings("unchecked")
	private AnalysisService seededService() throws IOException {
		Map<String, Object> fixture = JSON.readValue(Files.readString(SEED, StandardCharsets.UTF_8), Map.class);
		FormVersionRepository formVersions = mock(FormVersionRepository.class);
		Map<FormVersionId, FormVersion> versions = new HashMap<>();
		int latest = 0;
		Map<String, Object> latestDefinition = Map.of();
		for (Object item : (List<Object>) fixture.get("form_versions")) {
			Map<String, Object> entry = (Map<String, Object>) item;
			int version = (Integer) entry.get("form_version");
			Map<String, Object> definition = (Map<String, Object>) entry.get("form");
			versions.put(new FormVersionId(FORM_ID, version), new FormVersion(FORM_ID, version, definition, Instant.EPOCH));
			if (version > latest) {
				latest = version;
				latestDefinition = definition;
			}
		}
		when(formVersions.findById(any(FormVersionId.class)))
			.thenAnswer(call -> Optional.ofNullable(versions.get(call.<FormVersionId>getArgument(0))));
		Form form = new Form(OWNER, latestDefinition, Instant.EPOCH);
		ReflectionTestUtils.setField(form, "id", FORM_ID);
		ReflectionTestUtils.setField(form, "definitionVersion", latest);
		FormRepository forms = mock(FormRepository.class);
		when(forms.findById(FORM_ID)).thenReturn(Optional.of(form));

		List<Response> submitted = new ArrayList<>();
		int index = 0;
		for (Object item : (List<Object>) fixture.get("responses")) {
			Map<String, Object> row = (Map<String, Object>) item;
			List<Answer> answers = new ArrayList<>();
			for (Object answer : (List<Object>) row.get("answers")) {
				Map<String, Object> entry = (Map<String, Object>) answer;
				answers.add(new Answer((String) entry.get("question_id"), entry.get("value")));
				if (entry.get("value") instanceof String text && isTextQuestion((String) entry.get("question_id"))) {
					answerTexts.add(text);
					answerTexts.add(ContactMasker.mask(text));
				}
			}
			if (!"submitted".equals(row.get("status"))) {
				continue;
			}
			Response response = new Response(FORM_ID, OWNER, (Integer) row.get("form_version"), ResponseStatus.SUBMITTED,
					answers, Boolean.TRUE.equals(row.get("ai_summary_agreed")), null,
					Instant.parse((String) row.get("submitted_at")));
			ReflectionTestUtils.setField(response, "id", UUID.fromString("00000000-0000-0000-0000-%012d".formatted(++index)));
			submitted.add(response);
		}
		ResponseRepository responses = mock(ResponseRepository.class);
		when(responses.findSubmittedNotDeletedByFormId(FORM_ID)).thenReturn(submitted);

		var settings = RagConfiguration.load();
		SummaryService summaries = new SummaryService(new ThemeClassifier(llm, settings), new SummaryWriter(llm), llm, settings);
		return new AnalysisService(forms, formVersions, responses, parser, matcher, new RequestContextSchema(), summaries);
	}

	// form_summary.json의 단답·장문 문항. 선택형(q6 학과, q7 지원 분야)의 답은 제작자가 만든 선택지 문구라 뺀다.
	private static boolean isTextQuestion(String questionId) {
		return List.of("q1", "q2", "q3", "q4", "q5", "q8", "q9", "q10").contains(questionId);
	}

	private AnalyzeView ask(String body) {
		return service.analyze(new AnalyzeCommand(OWNER, FORM_ID.toString(), body));
	}

	private List<String> lines() throws IOException {
		return Files.exists(file) ? Files.readAllLines(file, StandardCharsets.UTF_8) : List.of();
	}

	private JsonNode onlyLine() throws IOException {
		List<String> lines = lines();
		assertThat(lines).hasSize(1);
		return JSON.readTree(lines.get(0));
	}

	private static void assertCommonFields(JsonNode line) {
		assertThat(line.path("request_id").asString()).matches("[0-9a-f-]{36}");
		assertThat(line.path("ts").asString()).isEqualTo("2026-12-01T00:00:00Z");
		assertThat(line.path("form_id").asString()).isEqualTo(FORM_ID.toString());
		assertThat(line.path("user").asString()).matches("u_[0-9a-f]{12}");
		assertThat(line.has("input")).isTrue();
		for (String stage : List.of("scope", "parse", "correction", "clarify", "match", "evaluate", "summary")) {
			assertThat(line.path("stages").has(stage)).as("stages." + stage).isTrue();
		}
		assertThat(line.path("llm_calls").isArray()).isTrue();
		assertThat(line.path("versions").path("commit").asString()).isEqualTo("abc1234");
		assertThat(line.path("versions").path("prompt_version").asString()).isEqualTo("2");
		assertThat(line.path("versions").path("prompts").has("parse_query.md")).isTrue();
		assertThat(line.path("versions").path("models").path("embedding").asString()).isEqualTo("text-embedding-3-small");
		assertThat(line.path("latency_ms").isNumber()).isTrue();
		assertThat(line.toString()).doesNotContain(OWNER.toString());
	}

	@Test
	void 성공한_count_요청은_단계별_결과와_출력을_한_줄로_남긴다() throws IOException {
		when(parser.parse(anyString(), nullable(String.class)))
			.thenReturn("{\"conditions\":[\"소프트웨어학과\"],\"operation\":\"count\"}");
		when(matcher.match(anyList(), anyList()))
			.thenReturn(List.of(new ConditionMatch("소프트웨어학과", 1, "q6", MatchKind.OPTION, "소프트웨어학과")));

		AnalyzeView view = ask("{\"query\":\"소프트웨어학과 지원자 몇 명?\"}");

		JsonNode line = onlyLine();
		assertCommonFields(line);
		assertThat(line.path("input").path("kind").asString()).isEqualTo("query");
		assertThat(line.path("input").path("query").asString()).isEqualTo("소프트웨어학과 지원자 몇 명?");
		JsonNode stages = line.path("stages");
		assertThat(stages.path("scope").path("clarify").asBoolean(true)).isFalse();
		assertThat(stages.path("parse").path("attempts").asInt()).isEqualTo(1);
		assertThat(stages.path("parse").path("output").path("operation").asString()).isEqualTo("count");
		assertThat(stages.path("correction").path("after").path("conditions").get(0).asString()).isEqualTo("소프트웨어학과");
		assertThat(stages.path("clarify").isNull()).isTrue();
		JsonNode entry = stages.path("match").path("entries").get(0);
		assertThat(entry.path("form_version").asInt()).isEqualTo(1);
		assertThat(entry.path("question_id").asString()).isEqualTo("q6");
		assertThat(entry.path("kind").asString()).isEqualTo("option");
		assertThat(entry.path("option").asString()).isEqualTo("소프트웨어학과");
		assertThat(entry.path("via").asString()).isEqualTo("rule");
		assertThat(stages.path("evaluate").path("count").asInt()).isEqualTo(view.result().count());
		assertThat(stages.path("evaluate").path("response_id_count").asInt()).isEqualTo(view.result().count());
		assertThat(stages.path("evaluate").path("response_ids").size()).isEqualTo(view.result().count());
		assertThat(stages.path("evaluate").has("not_evaluable_count")).isTrue();
		assertThat(stages.path("summary").isNull()).isTrue();
		assertThat(line.path("output").path("status").asString()).isEqualTo("ok");
		assertThat(line.path("output").path("operation").asString()).isEqualTo("count");
		assertThat(line.path("output").path("count").asInt()).isEqualTo(view.result().count());
		assertThat(line.path("error").isNull()).isTrue();
	}

	@Test
	void 요약_요청의_줄에는_응답자가_쓴_글이_없고_개수와_ID와_라벨만_있다() throws IOException {
		AnalyzeView view = ask("{\"context\":{\"conditions\":[],\"operation\":\"summarize\"}}");

		assertThat(view.result().summary().status()).isEqualTo("ok");
		String raw = Files.readString(file, StandardCharsets.UTF_8);
		JsonNode line = onlyLine();
		assertCommonFields(line);
		assertThat(line.path("input").path("kind").asString()).isEqualTo("context");
		JsonNode summary = line.path("stages").path("summary");
		assertThat(summary.path("status").asString()).isEqualTo("ok");
		assertThat(summary.path("excluded_no_consent_count").asInt()).isEqualTo(view.result().summary().excludedNoConsentCount());
		JsonNode themes = summary.path("items").get(0).path("themes");
		assertThat(themes.get(0).path("label").asString()).isEqualTo("행사 경험");
		assertThat(themes.get(0).path("count").asInt()).isPositive();
		assertThat(themes.get(0).path("response_ids").size()).isEqualTo(themes.get(0).path("count").asInt());
		assertThat(themes.get(0).path("evidence_response_ids").size()).isPositive();
		assertThat(themes.get(0).path("text_chars").asInt()).isEqualTo(WRITER_TEXT.length());
		assertThat(themes.get(0).has("text")).isFalse();
		assertThat(themes.get(0).has("evidence")).isFalse();

		// must_not_contain: 요약문, 시드의 글 답(원문과 가린 꼴), 근거 발췌(가린 답의 앞부분), 개인정보 값
		assertThat(raw).doesNotContain(WRITER_TEXT);
		assertThat(answerTexts).isNotEmpty();
		for (String text : answerTexts) {
			assertThat(raw).as("답 텍스트 " + text).doesNotContain(text);
		}
		for (var item : view.result().summary().items()) {
			if (item instanceof SummaryView.ThemesItem themesItem) {
				themesItem.themes()
					.forEach(theme -> theme.evidence()
						.forEach(evidence -> assertThat(raw).as("발췌").doesNotContain(evidence.excerpt())));
			}
		}
		assertThat(raw).doesNotContain("01000000001", "virtual01@example.com", "010-0000-0101", "contact01@example.com");
	}

	@Test
	void 의견_요약의_줄에는_질의_표현과_근거_응답_ID만_있다() throws IOException {
		AnalyzeView view = ask("{\"context\":{\"conditions\":[],\"operation\":\"summarize\",\"topic\":\"행사 기획\"}}");

		String raw = Files.readString(file, StandardCharsets.UTF_8);
		JsonNode topic = onlyLine().path("stages").path("summary").path("topic");
		assertThat(topic.path("query").asString()).isEqualTo("행사 기획");
		assertThat(topic.path("evidence_response_ids").size()).isEqualTo(view.result().summary().topic().evidence().size());
		assertThat(topic.has("text")).isFalse();
		assertThat(raw).doesNotContain(WRITER_TEXT);
		view.result().summary().topic().evidence().forEach(evidence -> assertThat(raw).doesNotContain(evidence.excerpt()));
	}

	@Test
	void 되묻기도_한_줄이고_사유와_판정_위치를_남긴다() throws IOException {
		AnalyzeView view = ask("{\"query\":\"버전 1만 분석해줘\"}");

		assertThat(view.status()).isEqualTo("clarify");
		JsonNode line = onlyLine();
		assertCommonFields(line);
		assertThat(line.path("stages").path("scope").path("clarify").asBoolean()).isTrue();
		assertThat(line.path("stages").path("clarify").path("at").asString()).isEqualTo("scope");
		assertThat(line.path("stages").path("clarify").path("reason").asString()).isEqualTo("unsupported_scope");
		assertThat(line.path("stages").path("parse").isNull()).isTrue();
		assertThat(line.path("output").path("status").asString()).isEqualTo("clarify");
		assertThat(line.path("output").path("reason").asString()).isEqualTo("unsupported_scope");
		assertThat(line.path("error").isNull()).isTrue();
		verify(parser, never()).parse(anyString(), nullable(String.class));
	}

	@Test
	void 매칭_뒤_되묻기는_after_matching으로_남는다() throws IOException {
		when(parser.parse(anyString(), nullable(String.class)))
			.thenReturn("{\"conditions\":[\"없는 조건\"],\"operation\":\"count\"}");
		when(matcher.match(anyList(), anyList())).thenReturn(List.of());

		ask("{\"query\":\"없는 조건 몇 명?\"}");

		JsonNode clarify = onlyLine().path("stages").path("clarify");
		assertThat(clarify.path("at").asString()).isEqualTo("after_matching");
		assertThat(clarify.path("reason").asString()).isEqualTo("unknown_condition");
	}

	@Test
	void 파서_형식_오류_두_번은_시도_횟수와_실패_사유를_남긴다() throws IOException {
		when(parser.parse(anyString(), nullable(String.class))).thenReturn("JSON이 아님", "{\"operation\":\"sum\"}");

		ask("{\"query\":\"전체 몇 명?\"}");

		JsonNode line = onlyLine();
		assertThat(line.path("stages").path("parse").path("attempts").asInt()).isEqualTo(2);
		assertThat(line.path("stages").path("parse").path("output").isNull()).isTrue();
		assertThat(line.path("stages").path("parse").path("failure").asString()).isNotBlank();
		assertThat(line.path("stages").path("clarify").path("at").asString()).isEqualTo("parse");
		assertThat(line.path("output").path("reason").asString()).isEqualTo("parse_failed");
	}

	@Test
	void LLM_실패는_503_오류_줄로_남고_응답은_그대로_실패한다() throws IOException {
		when(parser.parse(anyString(), nullable(String.class))).thenThrow(new DomainException(ErrorCode.LLM_UNAVAILABLE));

		assertThatThrownBy(() -> ask("{\"query\":\"소프트웨어학과 몇 명?\"}")).isInstanceOf(DomainException.class)
			.extracting(e -> ((DomainException) e).getErrorCode())
			.isEqualTo(ErrorCode.LLM_UNAVAILABLE);

		JsonNode line = onlyLine();
		assertCommonFields(line);
		assertThat(line.path("error").path("code").asString()).isEqualTo("llm_unavailable");
		assertThat(line.path("error").size()).isEqualTo(1);
		assertThat(line.path("output").isNull()).isTrue();
	}

	@Test
	void 형식_오류_400도_본문_없이_한_줄로_남는다() throws IOException {
		assertThatThrownBy(() -> ask("{\"query\":\"\",\"secret\":\"010-9999-8888\"}")).isInstanceOf(DomainException.class);

		JsonNode line = onlyLine();
		assertThat(line.path("input").path("kind").asString()).isEqualTo("invalid");
		assertThat(line.path("input").path("body_chars").asInt()).isPositive();
		assertThat(line.path("error").path("code").asString()).isEqualTo("invalid_context");
		assertThat(line.path("error").size()).isEqualTo(1);
		assertThat(line.toString()).doesNotContain("010-9999-8888", "secret");
	}

	@Test
	void 질문과_파서_출력_속_전화번호와_이메일은_가린다() throws IOException {
		when(parser.parse(anyString(), nullable(String.class)))
			.thenReturn("{\"conditions\":[\"010-1234-5678\",\"me@example.com\"],\"match\":\"all\",\"operation\":\"count\"}");
		when(matcher.match(anyList(), anyList())).thenReturn(List.of());

		ask("{\"query\":\"010-1234-5678이나 (02) 123-4567, me@example.com 쓴 사람 몇 명?\"}");

		String raw = Files.readString(file, StandardCharsets.UTF_8);
		assertThat(raw).doesNotContain("010-1234-5678", "123-4567", "me@example.com");
		JsonNode line = onlyLine();
		assertThat(line.path("input").path("query").asString()).contains("[전화번호]", "[이메일]");
		assertThat(line.path("stages").path("parse").path("output").path("conditions").toString()).contains("[전화번호]",
				"[이메일]");
	}

	@Test
	void 남의_폼이면_분석을_하지_않아_기록하지_않는다() {
		assertThatThrownBy(() -> service
			.analyze(new AnalyzeCommand(UUID.randomUUID(), FORM_ID.toString(), "{\"query\":\"몇 명?\"}")))
			.isInstanceOf(DomainException.class);

		assertThat(Files.exists(file)).isFalse();
	}

	@Test
	void 요청마다_한_줄씩_이어_쓰고_request_id가_다르다() throws IOException {
		ask("{\"query\":\"버전 1만 분석해줘\"}");
		ask("{\"query\":\"버전 2만 분석해줘\"}");

		List<String> lines = lines();
		assertThat(lines).hasSize(2);
		assertThat(JSON.readTree(lines.get(0)).path("request_id").asString())
			.isNotEqualTo(JSON.readTree(lines.get(1)).path("request_id").asString());
		assertThat(JSON.readTree(lines.get(0)).path("user").asString())
			.isEqualTo(JSON.readTree(lines.get(1)).path("user").asString());
	}

	@Test
	void 기록기가_없으면_파일을_만들지_않고_결과는_같다() throws IOException {
		AnalysisService plain = seededService();

		AnalyzeView view = plain.analyze(new AnalyzeCommand(OWNER, FORM_ID.toString(), "{\"query\":\"버전 1만 분석해줘\"}"));

		assertThat(view.status()).isEqualTo("clarify");
		assertThat(Files.exists(file)).isFalse();
	}

}

package com.opinio.passform.service.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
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
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import com.opinio.passform.domain.analysis.ConditionMatch;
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
import com.opinio.passform.llm.QueryParser;
import com.opinio.passform.repository.FormRepository;
import com.opinio.passform.repository.FormVersionRepository;
import com.opinio.passform.repository.ResponseRepository;
import com.opinio.passform.service.analysis.AnalysisService.AnalyzeCommand;
import com.opinio.passform.trace.JsonlAnalysisTracer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// SPEC 5절 폼을 부르는 말 예외(개선 회차 R2, e32): 되살린 낱말이 폼을 부르는 말이고 매처가 연결하지 못하면 빼고 전체를 요약한다.
// 파서가 조건을 빠뜨렸을 때 일부 응답만 물은 질문이 전체 요약으로 나가지 않는지를 함께 본다(PR #205 리뷰의 재현 포함).
class FormNameSummaryTest {

	private static final UUID OWNER = UUID.randomUUID();

	private static final UUID FORM_ID = UUID.randomUUID();

	private static final String TITLE = "진로 특강 행사 만족도 조사";

	private static final String EMPTY_SUMMARY = "{\"conditions\":[],\"operation\":\"summarize\"}";

	private final QueryParser parser = mock(QueryParser.class);

	private final ConditionMatcher matcher = mock(ConditionMatcher.class);

	private final SummaryService summaries = mock(SummaryService.class);

	private AnalysisService service;

	private static Map<String, Object> form(String title, boolean aiSummary, String note, String... options) {
		return Map.of("title", title, "settings", Map.of("ai_summary", Map.of("enabled", aiSummary)), "sections",
				List.of(Map.of("section_id", "s1", "questions",
						List.of(Map.of("question_id", "q1", "question_note", note, "question_type", "multiple_choice", "options",
								List.of(options)),
								Map.of("question_id", "q2", "question_note", "좋았던 점", "question_type", "long_answer", "options",
										List.of())))));
	}

	private static Map<String, Object> gradeForm(String title) {
		return form(title, true, "학년", "1학년", "2학년");
	}

	// 버전마다 선택지 하나에 응답 하나씩 둔다. responded가 거짓이면 제출 응답이 없다.
	@SuppressWarnings("unchecked")
	private void given(boolean responded, List<Map<String, Object>> definitions) {
		FormVersionRepository versions = mock(FormVersionRepository.class);
		List<Response> submitted = new ArrayList<>();
		for (int version = 1; version <= definitions.size(); version++) {
			Map<String, Object> definition = definitions.get(version - 1);
			when(versions.findById(new FormVersionId(FORM_ID, version)))
				.thenReturn(Optional.of(new FormVersion(FORM_ID, version, definition, Instant.EPOCH)));
			Map<String, Object> section = ((List<Map<String, Object>>) definition.get("sections")).get(0);
			for (Object option : (List<Object>) ((List<Map<String, Object>>) section.get("questions")).get(0).get("options")) {
				Response response = new Response(FORM_ID, OWNER, version, ResponseStatus.SUBMITTED,
						List.of(new Answer("q1", option)), true, null, Instant.EPOCH);
				ReflectionTestUtils.setField(response, "id", UUID.randomUUID());
				submitted.add(response);
			}
		}
		Form form = new Form(OWNER, definitions.get(definitions.size() - 1), Instant.EPOCH);
		ReflectionTestUtils.setField(form, "id", FORM_ID);
		ReflectionTestUtils.setField(form, "definitionVersion", definitions.size());
		FormRepository forms = mock(FormRepository.class);
		when(forms.findById(FORM_ID)).thenReturn(Optional.of(form));
		ResponseRepository responses = mock(ResponseRepository.class);
		when(responses.findSubmittedNotDeletedByFormId(FORM_ID)).thenReturn(responded ? submitted : List.of());
		when(summaries.summarize(any(), anyList(), anyList()))
			.thenReturn(new SummaryService.Outcome(new SummaryView("ok", 0, List.of(), null), List.of()));
		when(matcher.match(anyList(), anyList())).thenReturn(List.of());
		service = new AnalysisService(forms, versions, responses, parser, matcher, new RequestContextSchema(), summaries);
	}

	private void given(Map<String, Object> definition) {
		given(true, List.of(definition));
	}

	private void matcherLinks(String condition, String option) {
		when(matcher.match(anyList(), anyList()))
			.thenReturn(List.of(new ConditionMatch(condition, 1, "q1", MatchKind.OPTION, option)));
	}

	private AnalyzeView ask(String query, String parserOutput) {
		when(parser.parse(anyString(), nullable(String.class))).thenReturn(parserOutput);
		return service.analyze(new AnalyzeCommand(OWNER, FORM_ID.toString(),
				JsonMapper.builder().build().writeValueAsString(Map.of("query", query))));
	}

	private AnalyzeView ask(String query) {
		return ask(query, EMPTY_SUMMARY);
	}

	private void assertWholeSummary(AnalyzeView view, int count) {
		assertThat(view.status()).isEqualTo("ok");
		assertThat(view.context().conditions()).isEmpty();
		assertThat(view.matched()).isEmpty();
		assertThat(view.result().count()).isEqualTo(count);
	}

	private void assertClarify(AnalyzeView view, String reason) {
		assertThat(view.status()).isEqualTo("clarify");
		assertThat(view.clarify().reason()).isEqualTo(reason);
		verify(summaries, never()).summarize(any(), anyList(), anyList());
	}

	@ParameterizedTest
	@ValueSource(strings = { "행사 결과 전체 요약해줘", "행사의 결과 요약해줘", "특강 전체 요약해줘", "행사 설문 결과 요약해줘", "만족도조사 결과 정리해줘", "설문지 결과 전체 요약해줘",
			"설문 조사 결과 전체 요약해줘", "앙케트 결과 요약해줘" })
	void 폼을_부르는_말이고_매처가_연결하지_못하면_전체를_요약한다(String query) {
		given(gradeForm(TITLE));

		assertWholeSummary(ask(query), 2);
	}

	@Test
	void 매처가_폼을_부르는_말을_선택지와_연결하면_그_응답만_요약한다() {
		given(form(TITLE, true, "알게 된 경로", "오프라인 모임", "온라인 공지"));
		matcherLinks("행사", "오프라인 모임");

		AnalyzeView view = ask("행사 결과 전체 요약해줘");

		assertThat(view.context().conditions()).containsExactly("행사");
		assertThat(view.result().count()).isEqualTo(1);
	}

	// PR #205 리뷰 재현 2·3: 매처가 연결하면 그 응답만, 매처가 놓쳐도 전체 요약으로 가지 않는다.
	@ParameterizedTest
	@CsvSource({ "신입, 신입 경력 채용 설문, 신규 입사자, 경력 입사자", "미참석, 참석 미참석 특강 설문, 결석, 출석" })
	void 폼을_부르는_말이_아니면_제목에_있어도_조건으로_둔다(String word, String title, String option, String other) {
		given(form(title, true, "구분", option, other));
		assertClarify(ask(word + " 결과 전체 요약해줘"), "unknown_condition");

		matcherLinks(word, option);
		AnalyzeView linked = ask(word + " 결과 전체 요약해줘");
		assertThat(linked.context().conditions()).containsExactly(word);
		assertThat(linked.result().count()).isEqualTo(1);
	}

	// PR #205 리뷰 재현 1·3.
	@Test
	void 되살린_낱말이_둘_이상이면_매칭_전에_되묻는다() {
		given(form("행사 만족도 조사", true, "참여 빈도", "가장 많이", "가끔"));
		assertClarify(ask("행사 '가장 많이' 결과 전체 요약해줘"), "missing_match");

		given(form("경험 없는 신규 지원 설문", true, "구분", "신규", "기존"));
		assertClarify(ask("경험 없는 결과 전체 요약해줘"), "missing_match");
		verify(matcher, never()).match(anyList(), anyList());
	}

	@ParameterizedTest
	@CsvSource({ "오늘, 오늘 행사 만족도 조사", "최근, 최근 본 영화 설문", "1차, 1차 2차 모집 지원서", "인문대, 인문대 공대 연합 행사 만족도", "재학생, 재학생 졸업생 진로 설문",
			"경험없는, 경험 없는 신규 지원 설문", "신청, 행사 신청 설문", "교육, 교육 만족도 설문" })
	void 제목에_있어도_범위나_집단을_가리키는_말은_되묻는다(String word, String title) {
		given(gradeForm(title));

		assertClarify(ask(word + " 결과 전체 요약해줘"), "unknown_condition");
	}

	@ParameterizedTest
	@CsvSource({ "행사 제출 결과 전체 요약해줘, 제출, 미제출", "행사 모두 결과 요약해줘, 모두, 첫째 날", "행사 정리 결과 전체 요약해줘, 정리, 안내" })
	void 일반어와_같은_선택지가_원문에_있으면_되묻는다(String query, String option, String other) {
		given(form(TITLE, true, "구분", option, other));

		assertClarify(ask(query), "unknown_condition");
	}

	// PR #208 리뷰 1: 일반어로만 된 여러 낱말 선택지가 원문에 그대로 있으면 일부 응답을 물은 것이다.
	@ParameterizedTest
	@CsvSource({ "행사 모두 제출 결과 전체 요약해줘, 모두 제출", "행사 전체 제출 결과 요약해줘, 전체 제출" })
	void 일반어로만_된_여러_낱말_선택지가_원문에_있으면_되묻는다(String query, String option) {
		given(form(TITLE, true, "제출 범위", option, "일부"));

		assertClarify(ask(query), "unknown_condition");
	}

	// PR #208 2차 리뷰 2: 선택지 사이가 공백 여러 칸이나 탭이어도 같은 선택지다.
	@ParameterizedTest
	@ValueSource(strings = { "행사 모두  제출 결과 전체 요약해줘", "행사 모두\t제출 결과 전체 요약해줘" })
	void 선택지_사이_공백이_여러_칸이어도_되묻는다(String query) {
		given(form(TITLE, true, "제출 범위", "모두 제출", "일부"));

		assertClarify(ask(query), "unknown_condition");
	}

	@Test
	void 빈_선택지가_있어도_끝난다() {
		given(form(TITLE, true, "학년", "", "1학년"));

		assertTimeoutPreemptively(Duration.ofSeconds(10), () -> assertWholeSummary(ask("행사 결과 전체 요약해줘?"), 2));
	}

	@ParameterizedTest
	@CsvSource({ "행사 결과 전체 요약해줘, 맡은 일, 행사 기획", "행사 결과 전체 요약해줘, 행사에 참석하나요?, 예", "조사 결과 전체 요약해줘, 맡은 일, 자료조사" })
	void 선택지나_문항_문구와_겹치면_되묻는다(String query, String note, String option) {
		given(form(TITLE, true, note, option, "그 밖"));

		assertClarify(ask(query), "unknown_condition");
	}

	@ParameterizedTest
	@ValueSource(strings = { "행사 요약해줘", "행사 의견 전체 요약해줘", "행사 학생 전체 요약해줘", "행사만 결과 요약해줘", "행사 아닌 결과 요약해줘", "축제 결과 전체 요약해줘" })
	void 결과_전체를_부르는_말이_아니거나_제목에_없으면_되묻는다(String query) {
		given(gradeForm(TITLE));

		assertClarify(ask(query), "unknown_condition");
	}

	@Test
	void 행사_이름은_응답이_남은_모든_버전의_제목에_있어야_한다() {
		given(true, List.of(gradeForm("봄 축제 만족도 조사"), gradeForm("가을 행사 만족도 조사")));
		assertClarify(ask("축제 결과 전체 요약해줘"), "unknown_condition");

		given(true, List.of(gradeForm("봄 축제 만족도 조사"), gradeForm("가을 축제 만족도 조사")));
		assertWholeSummary(ask("축제 결과 전체 요약해줘"), 4);
	}

	// PR #208 리뷰 2: 여러 행사를 묶은 제목에서 그중 하나를 부르면 일부 집단일 수 있다.
	@Test
	void 여러_행사를_묶은_제목에서_하나를_부르면_되묻는다() {
		given(form("진로 특강 및 진학 설명회 만족도 조사", true, "참석 프로그램", "직무 전문가 강연", "입시 안내"));
		assertClarify(ask("특강 결과 전체 요약해줘"), "unknown_condition");

		matcherLinks("특강", "직무 전문가 강연");
		AnalyzeView linked = ask("특강 결과 전체 요약해줘");
		assertThat(linked.context().conditions()).containsExactly("특강");
		assertThat(linked.result().count()).isEqualTo(1);
	}

	@ParameterizedTest
	@ValueSource(strings = { "진로 특강, 진학 설명회 만족도 조사", "진로 특강 · 진학 설명회 만족도 조사", "진로 특강 ㆍ 진학 설명회 만족도 조사", "진로 특강 / 진학 설명회 만족도 조사",
			"진로 특강 & 진학 설명회 만족도 조사" })
	void 제목에_행사를_묶는_표시가_있으면_행사_이름_예외를_쓰지_않는다(String title) {
		given(gradeForm(title));

		assertClarify(ask("특강 결과 전체 요약해줘"), "unknown_condition");
	}

	// PR #208 2차 리뷰 1: 이음말·붙여 쓴 "및"·전각 기호로 묶은 제목도 여러 행사를 묶은 제목이다.
	@ParameterizedTest
	@CsvSource({ "진로 특강과 진학 설명회 만족도 조사, 설명회", "진로특강과 진학 설명회 만족도 조사, 설명회", "진학 설명회와 진로 특강 만족도 조사, 특강", "진로 특강이랑 진학 설명회 만족도 조사, 설명회",
			"진학 설명회랑 진로 특강 만족도 조사, 특강", "진로 특강 그리고 진학 설명회 만족도 조사, 설명회", "진로 특강 또는 진학 설명회 만족도 조사, 설명회",
			"진로 특강및 진학 설명회 만족도 조사, 설명회", "'진로 특강， 진학 설명회 만족도 조사', 설명회", "진로 특강 ／ 진학 설명회 만족도 조사, 설명회",
			"진로 특강 ＆ 진학 설명회 만족도 조사, 설명회" })
	void 이음말이나_전각_기호로_묶은_제목에서_하나를_부르면_되묻는다(String title, String word) {
		given(form(title, true, "참석 프로그램", "직무 전문가 강연", "입시 안내"));

		assertClarify(ask(word + " 결과 전체 요약해줘"), "unknown_condition");
	}

	// 목록 낱말이 아닌 말에 붙은 "과"("학과", "결과")는 묶음으로 보지 않는다.
	@ParameterizedTest
	@ValueSource(strings = { "소프트웨어학과 진로 특강 만족도 조사", "진로 특강 결과 만족도 조사" })
	void 목록_낱말이_아닌_말의_과는_묶은_제목이_아니다(String title) {
		given(gradeForm(title));

		assertWholeSummary(ask("특강 결과 전체 요약해줘"), 2);
	}

	// 알려진 한계(SPEC 5절): 한 행사 제목에서 선택지가 다른 글자로 하위 집단을 가리키고 매처가 연결하지 못하면 전체를 요약한다.
	@Test
	void 선택지가_다른_글자로_하위_집단을_가리키면_지금은_전체를_요약한다() {
		given(form("봄 축제 만족도 조사", true, "참여 행사", "대동제", "체육대회"));

		assertWholeSummary(ask("축제 결과 전체 요약해줘"), 2);
	}

	@Test
	void 일부_버전에서만_연결돼도_조건을_빼지_않는다() {
		given(true, List.of(form(TITLE, true, "경로", "오프라인 모임", "공지"), gradeForm(TITLE)));
		matcherLinks("행사", "오프라인 모임");

		AnalyzeView view = ask("행사 결과 전체 요약해줘");

		assertThat(view.context().conditions()).containsExactly("행사");
		assertThat(view.result().count()).isEqualTo(1);
		assertThat(view.coverage().notEvaluableCount()).isEqualTo(2);
	}

	@Test
	void 제출_응답이_없으면_예외를_쓰지_않는다() {
		given(false, List.of(gradeForm(TITLE)));

		assertClarify(ask("설문지 결과 전체 요약해줘"), "unknown_condition");
	}

	// 파서가 낸 조건이거나, 다른 키·결합 방식을 냈으면 예외를 쓰지 않는다. 빈 문자열도 낸 것으로 본다.
	@ParameterizedTest
	@ValueSource(strings = { "{\"conditions\":[\"행사\"],\"operation\":\"summarize\"}",
			"{\"conditions\":[],\"match\":\"any\",\"operation\":\"summarize\"}",
			"{\"conditions\":[],\"match\":\"not\",\"operation\":\"summarize\"}",
			"{\"conditions\":[],\"operation\":\"summarize\",\"sort\":{\"by\":\"행사\",\"order\":\"asc\"}}",
			"{\"conditions\":[],\"operation\":\"summarize\",\"target\":\"\"}",
			"{\"conditions\":[],\"operation\":\"summarize\",\"topic\":\" \"}", "{\"conditions\":[],\"operation\":\"count\"}",
			"{\"conditions\":[],\"operation\":\"list\"}" })
	void 파서가_조건_없는_요약만_낸_것이_아니면_되묻는다(String parserOutput) {
		given(gradeForm(TITLE));

		assertClarify(ask("행사 결과 전체 요약해줘", parserOutput), "unknown_condition");
	}

	@Test
	void 돌려준_context를_다시_보내면_같은_결과이고_조건이_든_context와_내보내기는_되묻는다() {
		given(gradeForm(TITLE));
		AnalyzeView fromQuery = ask("행사 결과 전체 요약해줘");
		JsonMapper json = JsonMapper.builder().build();

		AnalyzeView again = service.analyze(new AnalyzeCommand(OWNER, FORM_ID.toString(),
				json.writeValueAsString(Map.of("context", fromQuery.context()))));
		assertThat(again.context()).isEqualTo(fromQuery.context());
		assertWholeSummary(again, 2);

		Map<String, Object> conditioned = new LinkedHashMap<>(Map.of("conditions", List.of("행사"), "operation", "summarize"));
		AnalyzeView clarify = service.analyze(new AnalyzeCommand(OWNER, FORM_ID.toString(),
				json.writeValueAsString(Map.of("context", conditioned))));
		assertThat(clarify.clarify().reason()).isEqualTo("unknown_condition");
		JsonNode exported = json.valueToTree(conditioned);
		assertThat(service.selectForExport(service.requireOwnedForm(OWNER, FORM_ID.toString()), exported).clarify().reason())
			.isEqualTo("unknown_condition");
	}

	@Test
	void AI_요약이_꺼진_폼은_그대로_summary_disabled다() {
		given(form(TITLE, false, "학년", "1학년", "2학년"));

		assertClarify(ask("행사 결과 전체 요약해줘"), "summary_disabled");
	}

	@Test
	void 매처_호출이_실패하면_전체_요약이_아니라_503이다() {
		given(gradeForm(TITLE));
		when(matcher.match(anyList(), anyList())).thenThrow(new DomainException(ErrorCode.LLM_UNAVAILABLE));

		assertThatThrownBy(() -> ask("행사 결과 전체 요약해줘")).isInstanceOf(DomainException.class)
			.extracting(thrown -> ((DomainException) thrown).getErrorCode())
			.isEqualTo(ErrorCode.LLM_UNAVAILABLE);
		verify(summaries, never()).summarize(any(), anyList(), anyList());
	}

	@Test
	void 추적_기록에_매처에_보낸_조건과_뺀_낱말이_남는다(@TempDir Path dir) throws IOException {
		given(gradeForm(TITLE));
		Path file = dir.resolve("trace.jsonl");
		service.setTracer(new JsonlAnalysisTracer(true, file.toString(), "trace-test-secret", "abc1234",
				Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneOffset.UTC)));

		ask("행사 결과 전체 요약해줘");

		JsonNode stages = JsonMapper.builder().build().readTree(Files.readString(file, StandardCharsets.UTF_8)).path("stages");
		assertThat(stages.path("correction").path("after").path("conditions").path(0).asString()).isEqualTo("행사");
		assertThat(stages.path("match").path("dropped_form_names").path(0).asString()).isEqualTo("행사");
		assertThat(stages.path("evaluate").path("count").asInt()).isEqualTo(2);
	}

}

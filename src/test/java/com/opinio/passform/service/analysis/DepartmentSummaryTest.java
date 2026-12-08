package com.opinio.passform.service.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.opinio.passform.domain.analysis.RagSettings;
import com.opinio.passform.domain.analysis.ResponseStatus;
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
import com.opinio.passform.llm.SummaryWriter;
import com.opinio.passform.llm.ThemeClassifier;
import com.opinio.passform.repository.FormRepository;
import com.opinio.passform.repository.FormVersionRepository;
import com.opinio.passform.repository.ResponseRepository;
import com.opinio.passform.service.analysis.AnalysisService.AnalyzeCommand;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// 학과 형식 문항은 개인정보 문항이라 값이 LLM·임베딩 요청에 없고 요약 대상도 아니다(AGENTS 3절 1항, AC92).
// 외부 호출 경계(LlmClient, EmbeddingClient)만 모의 객체이고 그 경계가 받은 요청 본문을 본다.
class DepartmentSummaryTest {

	private static final UUID OWNER = UUID.randomUUID();

	private static final UUID FORM_ID = UUID.fromString("00000000-0000-0000-0000-00000000d000");

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private static final RagSettings SETTINGS = new RagSettings(3, 0.2, 3, 0.35, 50, 300, 6, 200);

	/** 빌더가 만든 학과 형식 문항(profile_key: department). */
	private static final Map<String, Object> KEYED = question("q1", "학과", Map.of("profile_key", "department"));

	/** 정의를 직접 가져와 profile_key가 없는 학과 형식 문항. 형식만으로도 개인정보 문항이다. */
	private static final Map<String, Object> UNKEYED = question("q2", "복수전공 학과", Map.of());

	private static final Map<String, Object> MOTIVE = Map.of("question_id", "q3", "question_note", "지원 동기",
			"question_type", "long_answer", "options", List.of());

	private final FakeLlm llm = new FakeLlm();

	private static Map<String, Object> question(String id, String note, Map<String, Object> extra) {
		Map<String, Object> question = new HashMap<>(extra);
		question.put("question_id", id);
		question.put("question_note", note);
		question.put("question_type", "short_answer");
		question.put("options", List.of());
		question.put("input_format", Map.of("kind", "department"));
		return question;
	}

	private AnalyzeView ask(String context) {
		Map<String, Object> definition = Map.of("settings", Map.of("ai_summary", Map.of("enabled", true)), "sections",
				List.of(Map.of("section_id", "s1", "questions", List.of(KEYED, UNKEYED, MOTIVE))));
		FormVersionRepository formVersions = mock(FormVersionRepository.class);
		when(formVersions.findById(new FormVersionId(FORM_ID, 1)))
			.thenReturn(Optional.of(new FormVersion(FORM_ID, 1, definition, Instant.EPOCH)));
		Form form = new Form(OWNER, definition, Instant.EPOCH);
		ReflectionTestUtils.setField(form, "id", FORM_ID);
		ReflectionTestUtils.setField(form, "definitionVersion", 1);
		FormRepository forms = mock(FormRepository.class);
		when(forms.findById(FORM_ID)).thenReturn(Optional.of(form));
		List<Response> responses = List.of(response(1, "소프트웨어학과", "경영학과", "백엔드를 배우고 싶어요"),
				response(2, "가상데이터학과", "가상디자인학과", "기획을 해 보고 싶어요"));
		ResponseRepository repository = mock(ResponseRepository.class);
		when(repository.findSubmittedNotDeletedByFormId(FORM_ID)).thenReturn(responses);
		ConditionMatcher matcher = mock(ConditionMatcher.class);
		when(matcher.match(anyList(), anyList())).thenReturn(List.of());
		SummaryService summaries = new SummaryService(new ThemeClassifier(llm, SETTINGS), new SummaryWriter(llm), llm,
				SETTINGS);
		AnalysisService service = new AnalysisService(forms, formVersions, repository, mock(QueryParser.class), matcher,
				new RequestContextSchema(), summaries);
		return service.analyze(new AnalyzeCommand(OWNER, FORM_ID.toString(), "{\"context\":" + context + "}"));
	}

	private static Response response(int index, String department, String second, String motive) {
		Response response = new Response(FORM_ID, OWNER, 1, ResponseStatus.SUBMITTED,
				List.of(new Answer("q1", department), new Answer("q2", second), new Answer("q3", motive)), true, null,
				Instant.EPOCH);
		ReflectionTestUtils.setField(response, "id", UUID.fromString("00000000-0000-0000-0000-%012d".formatted(index)));
		return response;
	}

	@Test
	void 전체_요약의_LLM_임베딩_요청_본문에_학과_값이_없다() {
		AnalyzeView view = ask("{\"conditions\":[],\"operation\":\"summarize\"}");

		assertThat(view.status()).isEqualTo("ok");
		assertThat(llm.requests).isNotEmpty();
		assertThat(llm.embedded).isNotEmpty();
		assertThat(llm.everything()).doesNotContain("소프트웨어학과", "경영학과", "가상데이터학과", "가상디자인학과")
			.contains("백엔드를 배우고 싶어요");
	}

	@Test
	void 학과_요약은_unsummarizable_field이고_외부_호출이_없다() {
		for (String target : List.of("학과", "복수전공 학과")) {
			AnalyzeView view = ask("{\"conditions\":[],\"operation\":\"summarize\",\"target\":\"" + target + "\"}");

			assertThat(view.status()).isEqualTo("clarify");
			assertThat(view.clarify().reason()).isEqualTo("unsummarizable_field");
		}
		assertThat(llm.requests).isEmpty();
		assertThat(llm.embedded).isEmpty();
	}

	/** 외부 호출 경계. 받은 요청을 모두 남기고, 받은 답마다 같은 라벨과 높은 점수를 준다. */
	private static final class FakeLlm implements LlmClient, EmbeddingClient {

		private final List<LlmRequest> requests = new ArrayList<>();

		private final List<List<String>> embedded = new ArrayList<>();

		@Override
		public String respond(LlmRequest request) {
			requests.add(request);
			if ("select_themes".equals(request.purpose())) {
				return "{\"themes\":[\"주제\"]}";
			}
			if (!"classify_themes".equals(request.purpose())) {
				return "{\"text\":\"요약 문장\"}";
			}
			String input = request.input();
			JsonNode answers = JSON.readTree(input.substring(input.indexOf("<answers>") + 9, input.indexOf("</answers>")));
			List<Map<String, String>> labels = new ArrayList<>();
			for (JsonNode item : answers) {
				labels.add(Map.of("key", item.path("key").asString(), "label", "주제"));
			}
			return JSON.writeValueAsString(Map.of("labels", labels));
		}

		@Override
		public List<double[]> embed(String purpose, List<String> texts) {
			embedded.add(texts);
			List<double[]> vectors = new ArrayList<>();
			for (int index = 0; index < texts.size(); index++) {
				vectors.add(new double[] { 0.9, Math.sqrt(1 - 0.81) });
			}
			return vectors;
		}

		String everything() {
			return requests.toString() + embedded;
		}

	}

}

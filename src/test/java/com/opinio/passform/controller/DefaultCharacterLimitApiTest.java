package com.opinio.passform.controller;

import static com.opinio.passform.support.FormDefinitions.definition;
import static com.opinio.passform.support.FormDefinitions.limited;
import static com.opinio.passform.support.FormDefinitions.question;
import static com.opinio.passform.support.FormDefinitions.section;
import static com.opinio.passform.support.FormDefinitions.text;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.opinio.passform.domain.analysis.ResponseStatus;
import com.opinio.passform.domain.form.Form;
import com.opinio.passform.domain.form.FormVersion;
import com.opinio.passform.domain.response.Answer;
import com.opinio.passform.domain.response.Response;
import com.opinio.passform.repository.FormRepository;
import com.opinio.passform.repository.FormVersionRepository;
import com.opinio.passform.repository.ResponseRepository;
import com.opinio.passform.repository.UserRepository;
import com.opinio.passform.support.GuardContextTest;
import com.opinio.passform.support.TestData;

import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;

import tools.jackson.databind.json.JsonMapper;

// 제작자가 글자 수를 정하지 않은 단답·장문에도 서버 기본 상한(단답 1,000자, 장문 20,000자)이 걸린다(보안 감사 H-1, AC53 기준).
// 판정은 "제작자 값과 기본 상한 중 작은 값"이다. 수정 때 저장된 답과 같은 답에는 기본 상한을 걸지 않는다. 초안은 상한을 넘어도 저장한다.
// 문맥은 GuardContextTest를 함께 쓴다. 그 문맥에서는 MockMvc csrf() 대신 쿠키·헤더 토큰을 보낸다.
@Transactional
class DefaultCharacterLimitApiTest extends GuardContextTest {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private static final Map<String, Object> DEFINITION = definition("all_questions",
			List.of(section("s1", text("short", false), question("long", "long_answer", false, List.of()),
					limited("long30k", "long_answer", 30_000), limited("long50", "long_answer", 50))));

	@Autowired
	private WebApplicationContext context;

	@Autowired
	private UserRepository users;

	@Autowired
	private FormRepository forms;

	@Autowired
	private FormVersionRepository versions;

	@Autowired
	private ResponseRepository responses;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private EntityManager entityManager;

	private MockMvc mockMvc;

	private UUID respondentId;

	private UUID formId;

	// 화면과 같게 쿠키의 토큰을 X-XSRF-TOKEN 헤더로 보낸다.
	private static MockHttpServletRequest csrfHeader(MockHttpServletRequest request) {
		String token = UUID.randomUUID().toString();
		request.setCookies(new Cookie("XSRF-TOKEN", token));
		request.addHeader("X-XSRF-TOKEN", token);
		return request;
	}

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		UUID ownerId = users.saveAndFlush(TestData.newUser()).getId();
		respondentId = users.saveAndFlush(TestData.newUser()).getId();
		formId = forms.saveAndFlush(new Form(ownerId, DEFINITION, TestData.NOW)).getId();
		versions.saveAndFlush(new FormVersion(formId, 1, DEFINITION, TestData.NOW));
		jdbc.update("update forms set status = 'OPEN', definition_version = 1 where form_id = ?", formId);
		entityManager.clear();
		Form form = forms.findById(formId).orElseThrow();
		ReflectionTestUtils.setField(form, "editable", true);
		forms.saveAndFlush(form);
	}

	private static String answers(Map<String, String> values) {
		List<Map<String, Object>> answers = new ArrayList<>();
		values.forEach((id, value) -> answers.add(Map.of("question_id", id, "value", value)));
		return JSON.writeValueAsString(answers);
	}

	private ResultActions submit(String questionId, int length) throws Exception {
		return mockMvc.perform(post("/forms/" + formId + "/responses").with(DefaultCharacterLimitApiTest::csrfHeader)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"form_version\":1,\"consent_agreed\":true,\"answers\":"
					+ answers(Map.of(questionId, "가".repeat(length))) + "}"));
	}

	private void assertRejected(ResultActions result, String questionId) throws Exception {
		result.andExpect(status().isBadRequest())
			.andExpect(content().json("{\"error\":\"character_limit_exceeded\",\"question_ids\":[\"" + questionId + "\"]}"));
	}

	@Test
	void 제작자_값이_없는_단답은_1000자까지_장문은_20000자까지다() throws Exception {
		submit("short", 1_000).andExpect(status().isCreated());
		assertRejected(submit("short", 1_001), "short");
		submit("long", 20_000).andExpect(status().isCreated());
		assertRejected(submit("long", 20_001), "long");
	}

	@Test
	void 제작자_값과_기본_상한_중_작은_값으로_판정한다() throws Exception {
		assertRejected(submit("long30k", 20_001), "long30k");
		submit("long30k", 20_000).andExpect(status().isCreated());
		assertRejected(submit("long50", 51), "long50");
		submit("long50", 50).andExpect(status().isCreated());
	}

	private UUID storedResponse(String longText, String long30kText) {
		List<Answer> content = new ArrayList<>(List.of(new Answer("short", "처음 답"), new Answer("long", longText),
				new Answer("long30k", long30kText)));
		return responses.saveAndFlush(new Response(formId, respondentId, 1, ResponseStatus.SUBMITTED, content, false, null,
				TestData.NOW)).getId();
	}

	private ResultActions edit(UUID responseId, Map<String, String> values) throws Exception {
		return mockMvc.perform(patch("/me/responses/" + responseId).with(user(respondentId.toString()))
			.with(DefaultCharacterLimitApiTest::csrfHeader)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"answers\":" + answers(values) + "}"));
	}

	@Test
	void 기본_상한_전에_낸_긴_답을_그대로_두면_다른_문항을_고칠_수_있고_그_답을_고치면_기본_상한을_건다() throws Exception {
		String stored = "가".repeat(25_000);
		UUID responseId = storedResponse(stored, stored);
		Map<String, String> unchanged = new LinkedHashMap<>();
		unchanged.put("short", "고친 답");
		unchanged.put("long", stored);
		unchanged.put("long30k", stored);

		edit(responseId, unchanged).andExpect(status().isOk()).andExpect(jsonPath("$.content[0].value").value("고친 답"));

		Map<String, String> longChanged = new LinkedHashMap<>(unchanged);
		longChanged.put("long", stored + "가");
		assertRejected(edit(responseId, longChanged), "long");
		Map<String, String> creatorChanged = new LinkedHashMap<>(unchanged);
		creatorChanged.put("long30k", stored + "가");
		assertRejected(edit(responseId, creatorChanged), "long30k");
	}

	@Test
	void 수정해도_제작자가_정한_상한은_저장된_답에도_건다() throws Exception {
		String stored = "가".repeat(51);
		UUID responseId = responses.saveAndFlush(new Response(formId, respondentId, 1, ResponseStatus.SUBMITTED,
				new ArrayList<>(List.of(new Answer("long50", stored))), false, null, TestData.NOW)).getId();

		assertRejected(edit(responseId, Map.of("long50", stored)), "long50");
	}

	@Test
	void 기본_상한을_넘는_답이_든_계정_초안도_저장한다() throws Exception {
		String draft = "가".repeat(20_001);

		mockMvc.perform(put("/me/forms/" + formId + "/response-draft").with(user(respondentId.toString()))
			.with(DefaultCharacterLimitApiTest::csrfHeader)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"form_version\":1,\"answers\":" + answers(Map.of("long", draft)) + "}"))
			.andExpect(status().isCreated());

		entityManager.flush();
		entityManager.clear();
		assertThat(responses.findDraft(respondentId, formId).orElseThrow().getContent())
			.containsExactly(new Answer("long", draft));
	}

}

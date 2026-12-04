package com.opinio.passform.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.opinio.passform.domain.analysis.ResponseStatus;
import com.opinio.passform.domain.form.Form;
import com.opinio.passform.domain.form.FormStatus;
import com.opinio.passform.domain.form.FormVersion;
import com.opinio.passform.domain.response.Response;
import com.opinio.passform.domain.user.User;
import com.opinio.passform.mail.ReminderMailer;
import com.opinio.passform.repository.FormRepository;
import com.opinio.passform.repository.FormVersionRepository;
import com.opinio.passform.repository.ResponseRepository;
import com.opinio.passform.repository.UserRepository;
import com.opinio.passform.service.DeadlineReminderService;
import com.opinio.passform.service.TrialCleanupService;
import com.opinio.passform.service.TrialPurger;
import com.opinio.passform.support.DatabaseTest;
import com.opinio.passform.support.GuardContextTest;
import com.opinio.passform.support.GuardContextTest.MovableClock;
import com.opinio.passform.support.SampleForms;
import com.opinio.passform.support.TestData;

import jakarta.servlet.http.Cookie;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// 로그인 없는 체험을 켠 서버(SPEC 4절, AC96). 실제 Postgres에 커밋하므로 트랜잭션으로 감싸지 않는다.
// 체험 데이터는 @AfterEach에서 시계를 25시간 돌리고 삭제 스케줄러로 지운다. Google 사용자와 실제 폼은 SQL로 지운다.
// 이 문맥은 체험 시작 횟수 제한을 실제 서버로도 보므로 MockMvc csrf()를 쓰지 않는다(GuardContextTest 주석). 쿠키와 헤더에 같은 토큰을 넣는다.
@TestPropertySource(properties = { "passform.guest-trial.enabled=true", "spring.datasource.hikari.maximum-pool-size=4" })
@Import(GuardContextTest.Clocks.class)
class TrialApiTest extends DatabaseTest {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private static final String TOKEN = "trial-test-token";

	// 예시 폼에 맞는 답. 이름·이메일은 지어낸 값이다.
	private static final String SAMPLE_ANSWERS = """
			{"form_version":1,"answers":[
			 {"question_id":"q1","value":"김예시"},{"question_id":"q2","value":"소프트웨어학과"},
			 {"question_id":"q3","value":"2학년"},{"question_id":"q4","value":"test-x@example.com"},
			 {"question_id":"q5","value":"개발"},{"question_id":"q6","value":["평일 저녁"]},
			 {"question_id":"q7","value":"직접 만들어 보고 싶어서 지원했습니다."}],
			 "consent_agreed":true,"ai_summary_agreed":true}
			""";

	// SampleForms.unbranched()에 맞는 답.
	private static final String REAL_ANSWERS = """
			{"form_version":1,"answers":[{"question_id":"q1","value":"1학년"},{"question_id":"q2","value":"김가상"}],
			 "consent_agreed":true}
			""";

	@MockitoBean
	private ReminderMailer mailer;

	@Autowired
	private WebApplicationContext context;

	@Autowired
	private MovableClock clock;

	@Autowired
	private UserRepository users;

	@Autowired
	private FormRepository forms;

	@Autowired
	private FormVersionRepository versions;

	@Autowired
	private ResponseRepository responses;

	@Autowired
	private TrialCleanupService cleanup;

	@Autowired
	private DeadlineReminderService reminders;

	@Autowired
	private TrialPurger purger;

	@Autowired
	private JdbcTemplate jdbc;

	private MockMvc mockMvc;

	private final List<UUID> googleUsers = new ArrayList<>();

	private final List<UUID> realForms = new ArrayList<>();

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
	}

	@AfterEach
	void cleanUp() {
		clock.advance(Duration.ofHours(25));
		cleanup.run();
		for (UUID form : realForms) {
			jdbc.update("delete from experience_ratings where form_id = ?", form);
			jdbc.update("delete from attachments where form_id = ?", form);
			jdbc.update("delete from notifications where form_id = ?", form);
			jdbc.update("delete from saved_forms where form_id = ?", form);
			jdbc.update("delete from responses where form_id = ?", form);
			jdbc.update("delete from form_versions where form_id = ?", form);
			jdbc.update("delete from forms where form_id = ?", form);
		}
		for (UUID user : googleUsers) {
			jdbc.update("delete from profiles where user_id = ?", user);
			jdbc.update("delete from notifications where user_id = ?", user);
			jdbc.update("delete from saved_forms where user_id = ?", user);
			jdbc.update("delete from users where user_id = ?", user);
		}
	}

	private static RequestPostProcessor csrfToken() {
		return request -> {
			request.setCookies(new Cookie("XSRF-TOKEN", TOKEN));
			request.addHeader("X-XSRF-TOKEN", TOKEN);
			return request;
		};
	}

	private record Trial(MockHttpSession session, UUID userId, UUID formId) {
	}

	private Trial startTrial(MockHttpSession previous) throws Exception {
		MvcResult result = mockMvc.perform(post("/trial").with(csrfToken()).session(previous))
			.andExpect(status().isCreated())
			.andReturn();
		MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
		UUID formId = UUID.fromString(JSON.readTree(result.getResponse().getContentAsString()).get("form_id").asString());
		UUID userId = forms.findById(formId).orElseThrow().getOwnerId();
		return new Trial(session, userId, formId);
	}

	private Trial startTrial() throws Exception {
		return startTrial(new MockHttpSession());
	}

	private JsonNode body(ResultActions actions) throws Exception {
		return JSON.readTree(actions.andReturn().getResponse().getContentAsString());
	}

	private UUID googleUser() {
		UUID id = users.saveAndFlush(TestData.newUser()).getId();
		googleUsers.add(id);
		return id;
	}

	private UUID realOpenForm(UUID ownerId) {
		Map<String, Object> definition = SampleForms.unbranched();
		Form form = new Form(ownerId, definition, TestData.NOW);
		ReflectionTestUtils.setField(form, "status", FormStatus.OPEN);
		ReflectionTestUtils.setField(form, "definitionVersion", 1);
		ReflectionTestUtils.setField(form, "slug", "real-" + UUID.randomUUID());
		UUID id = forms.saveAndFlush(form).getId();
		versions.saveAndFlush(new FormVersion(id, 1, definition, TestData.NOW));
		realForms.add(id);
		return id;
	}

	// 체험 사용자는 응답자 파일 첨부를 켤 수 없어 예시 정의에서 그 칸을 뺀다.
	private static String trialDefinition() {
		Map<String, Object> definition = SampleForms.unbranched();
		@SuppressWarnings("unchecked")
		List<Map<String, Object>> sections = (List<Map<String, Object>>) definition.get("sections");
		for (Map<String, Object> section : sections) {
			@SuppressWarnings("unchecked")
			List<Map<String, Object>> questions = (List<Map<String, Object>>) section.get("questions");
			questions.forEach(question -> question.remove("allow_response_files"));
		}
		return JSON.writeValueAsString(definition);
	}

	private ResultActions submit(UUID formId, String answers, RequestPostProcessor auth) throws Exception {
		var request = post("/forms/" + formId + "/responses").with(csrfToken())
			.contentType(MediaType.APPLICATION_JSON)
			.content(answers);
		return mockMvc.perform(auth == null ? request : request.with(auth));
	}

	private ResultActions submit(UUID formId, String answers, MockHttpSession session) throws Exception {
		return mockMvc.perform(post("/forms/" + formId + "/responses").with(csrfToken())
			.session(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content(answers));
	}

	private static void expectTrialLimit(ResultActions actions, String reason) throws Exception {
		actions.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").value("trial_limit_reached"))
			.andExpect(jsonPath("$.reason").value(reason));
	}

	// 지울 대상이 실제로 있는지 보려고 첨부·평가 행을 직접 넣는다. 파일 저장소는 부르지 않게 available은 false로 둔다.
	private void insertAttachment(UUID formId) {
		jdbc.update("""
				insert into attachments (attachment_id, form_id, response_id, question_id, filename, content_type, size_bytes,
				 s3_key, available, created_at) values (?, ?, null, null, 'a.png', 'image/png', 10, ?, false, ?)
				""", UUID.randomUUID(), formId, "test/" + UUID.randomUUID(), java.sql.Timestamp.from(clock.instant()));
	}

	private void insertRating(UUID formId, UUID responseId) {
		jdbc.update("""
				insert into experience_ratings (experience_rating_id, response_id, form_id, token_hash, token_issued_at,
				 rated_at, ease, improvement) values (?, ?, ?, 'hash', ?, ?, 'easy', '좋아요')
				""", UUID.randomUUID(), responseId, formId, java.sql.Timestamp.from(clock.instant()),
				java.sql.Timestamp.from(clock.instant()));
	}

	// 표의 행을 값 그대로 비교할 수 있게 JSON 문자열로 읽는다.
	private List<String> rows(String table, String column, UUID id) {
		return jdbc.queryForList("select row_to_json(t)::text from (select * from " + table + " where " + column
				+ " = ?) t order by 1", String.class, id);
	}

	// V5가 마지막 요청 시각 칸을 시각 형식(UTC 저장)으로 만들고 비어 있어도 되게 둔다. 기존 사용자 행은 값이 없다.
	@Test
	void 마지막_요청_시각_칸은_비어도_되는_timestamptz다() {
		Map<String, Object> column = jdbc.queryForMap("""
				select data_type, is_nullable from information_schema.columns
				where table_schema = current_schema() and table_name = 'users' and column_name = 'last_active_at'
				""");
		assertThat(column).containsEntry("data_type", "timestamp with time zone").containsEntry("is_nullable", "YES");
	}

	@Test
	void 체험_시작은_체험_사용자와_새_세션과_예시_폼_응답_12건을_일반_규칙으로_만든다() throws Exception {
		MockHttpSession previous = new MockHttpSession();
		String previousId = previous.getId();

		Trial trial = startTrial(previous);

		// 세션 고정 방지: 있던 세션은 버리고 새 ID의 세션에 로그인한다.
		assertThat(previous.isInvalid()).isTrue();
		assertThat(trial.session().getId()).isNotEqualTo(previousId);
		User user = users.findById(trial.userId()).orElseThrow();
		assertThat(user.isGuest()).isTrue();
		assertThat(user.getEmail()).endsWith("@passform.invalid");
		assertThat(user.getLastActiveAt()).isNotNull();

		mockMvc.perform(get("/me").session(trial.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.user_id").value(trial.userId().toString()))
			.andExpect(jsonPath("$.name").value("체험 사용자"));
		mockMvc.perform(get("/trial").session(trial.session()))
			.andExpect(jsonPath("$.enabled").value(true))
			.andExpect(jsonPath("$.active").value(true));
		mockMvc.perform(get("/trial")).andExpect(jsonPath("$.enabled").value(true)).andExpect(jsonPath("$.active").value(false));

		// 예시 폼: 배포(open)·버전 1·AI 요약 켬, 공유 링크는 없다.
		JsonNode created = body(mockMvc.perform(get("/me/created-forms").session(trial.session())).andExpect(status().isOk()));
		assertThat(created).hasSize(1);
		assertThat(created.get(0).get("title").asString()).isEqualTo("예시 동아리 지원서");
		assertThat(created.get(0).get("status").asString()).isEqualTo("open");
		assertThat(created.get(0).get("share_url").isNull()).isTrue();
		assertThat(created.get(0).get("response_count").asLong()).isEqualTo(12);
		mockMvc.perform(get("/forms/" + trial.formId() + "/definition").session(trial.session()))
			.andExpect(jsonPath("$.definition_version").value(1))
			.andExpect(jsonPath("$.settings.ai_summary.enabled").value(true))
			.andExpect(jsonPath("$.share_url").doesNotExist());

		// 결과 대시보드가 12건을 센다. 응답은 모두 비로그인 응답이고 필수 동의·AI 요약 동의를 했다.
		mockMvc.perform(get("/forms/" + trial.formId() + "/results").session(trial.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.response_count").value(12));
		List<Response> saved = responses.findSubmittedNotDeletedByFormId(trial.formId());
		assertThat(saved).hasSize(12).allSatisfy(response -> {
			assertThat(response.getUserId()).isNull();
			assertThat(response.isAiSummaryAgreed()).isTrue();
			assertThat(response.getFormVersion()).isEqualTo(1);
		});
	}

	// 검토(PR #207)와 사람 결정(12/5): 체험 세션만 유휴 24시간이다. 30분 자리를 비워도 체험이 끊기지 않는다.
	@Test
	void 체험_세션의_유휴_시간은_24시간이다() throws Exception {
		Trial trial = startTrial();

		assertThat(trial.session().getMaxInactiveInterval()).isEqualTo((int) Duration.ofHours(24).toSeconds());
	}

	@Test
	void 체험_시작은_내_폼함_4개와_제출_내역_3건과_프로필_하나를_미리_채운다() throws Exception {
		Trial trial = startTrial();

		// 내 폼함: 예시 제작자의 폼 4개. 셋은 제출했고 하나(마감 20시간 뒤)는 작성 중이다.
		JsonNode inbox = body(mockMvc.perform(get("/me/forms").session(trial.session())).andExpect(status().isOk()));
		assertThat(inbox).hasSize(4);
		List<String> titles = new ArrayList<>();
		inbox.forEach(item -> titles.add(item.get("title").asString()));
		assertThat(titles).containsExactlyInAnyOrder("🍕 종강 파티 메뉴 투표", "2026 겨울 계절학기 수강 신청 확인서",
				"중앙도서관 열람실 이용 만족도 조사", "🎄 연말 마니또 참가 신청");
		List<String> states = new ArrayList<>();
		inbox.forEach(item -> states.add(item.get("state").asString() + ":" + item.get("has_draft").asBoolean()));
		assertThat(states).containsExactlyInAnyOrder("submitted:false", "submitted:false", "submitted:false", "saved:true");

		// 제출 내역 3건은 체험 사용자의 로그인 응답이다. 내가 만든 폼에는 예시 동아리 지원서 하나뿐이다.
		mockMvc.perform(get("/me/responses").session(trial.session())).andExpect(jsonPath("$.length()").value(3));
		mockMvc.perform(get("/me/created-forms").session(trial.session())).andExpect(jsonPath("$.length()").value(1));
		mockMvc.perform(get("/me/profiles").session(trial.session()))
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].label").value("학교"))
			.andExpect(jsonPath("$[0].personal_info.name").value("김체험"));

		// 예시 폼은 체험용 폼이고 이 체험 세션에만 보인다. 공유 링크가 없다.
		UUID manito = null;
		for (JsonNode item : inbox) {
			if (item.get("state").asString().equals("saved")) {
				manito = UUID.fromString(item.get("form_id").asString());
			}
		}
		Form manitoForm = forms.findById(manito).orElseThrow();
		assertThat(manitoForm.getSlug()).isNull();
		User host = users.findById(manitoForm.getOwnerId()).orElseThrow();
		assertThat(host.isTrialHost()).isTrue();
		assertThat(host.getLastActiveAt()).isNull();
		mockMvc.perform(get("/forms/" + manito).session(trial.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.trial").value(true));
		mockMvc.perform(get("/forms/" + manito)).andExpect(status().isNotFound());
		mockMvc.perform(get("/forms/" + manito).session(startTrial().session())).andExpect(status().isNotFound());
		mockMvc.perform(get("/forms/" + manito + "/results").session(trial.session())).andExpect(status().isForbidden());

		// 작성 중인 답을 이어 받아 제출하면 제출 내역이 4건이 된다.
		JsonNode draft = body(mockMvc.perform(get("/me/forms/" + manito + "/response-draft").session(trial.session()))
			.andExpect(status().isOk()));
		assertThat(draft.get("answers")).hasSize(2);
		submit(manito, """
				{"form_version":1,"answers":[{"question_id":"q1","value":"눈사람"},{"question_id":"q2","value":"🍫 먹는 것"},
				 {"question_id":"q3","value":"올해도 고마웠어!"}],"consent_agreed":true,"draft_response_id":"%s"}
				""".formatted(draft.get("response_id").asString()), trial.session()).andExpect(status().isCreated());
		mockMvc.perform(get("/me/responses").session(trial.session())).andExpect(jsonPath("$.length()").value(4));
	}

	@Test
	void 체험_폼은_그_체험_세션에서만_열리고_응답할_수_있다() throws Exception {
		Trial trial = startTrial();
		Trial other = startTrial();
		UUID google = googleUser();

		mockMvc.perform(get("/forms/" + trial.formId()).session(trial.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.trial").value(true));
		mockMvc.perform(get("/forms/" + trial.formId())).andExpect(status().isNotFound());
		mockMvc.perform(get("/forms/" + trial.formId()).session(other.session())).andExpect(status().isNotFound());
		mockMvc.perform(get("/forms/" + trial.formId()).with(user(google.toString()))).andExpect(status().isNotFound());

		submit(trial.formId(), SAMPLE_ANSWERS, (RequestPostProcessor) null).andExpect(status().isNotFound());
		submit(trial.formId(), SAMPLE_ANSWERS, user(google.toString())).andExpect(status().isNotFound());
		submit(trial.formId(), SAMPLE_ANSWERS, other.session()).andExpect(status().isNotFound());
		mockMvc.perform(post("/me/saved-forms").with(user(google.toString()))
			.with(csrfToken())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"form_id\":\"" + trial.formId() + "\"}")).andExpect(status().isNotFound());

		// 본인은 로그인 응답자로 응답한다: 내 폼함과 제출 내역에 남는다.
		submit(trial.formId(), SAMPLE_ANSWERS, trial.session()).andExpect(status().isCreated());
		// 미리 채운 제출 내역 3건에 하나가 더해진다.
		mockMvc.perform(get("/me/responses").session(trial.session())).andExpect(jsonPath("$.length()").value(4));
		JsonNode inbox = body(mockMvc.perform(get("/me/forms").session(trial.session())));
		List<String> ownEntry = new ArrayList<>();
		inbox.forEach(item -> {
			if (item.get("form_id").asString().equals(trial.formId().toString())) {
				ownEntry.add(item.get("state").asString());
			}
		});
		assertThat(ownEntry).containsExactly("submitted");

		// 남의 체험 폼 결과는 지금처럼 403이다.
		mockMvc.perform(get("/forms/" + trial.formId() + "/results").session(other.session()))
			.andExpect(status().isForbidden());
	}

	@Test
	void 체험_사용자가_실제_폼에_응답하면_비로그인_응답이고_내_폼함_저장과_계정_초안은_거절한다() throws Exception {
		Trial trial = startTrial();
		UUID realForm = realOpenForm(googleUser());

		mockMvc.perform(get("/forms/" + realForm).session(trial.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.trial").value(false));
		UUID responseId = UUID.fromString(body(submit(realForm, REAL_ANSWERS, trial.session()).andExpect(status().isCreated()))
			.get("response_id")
			.asString());

		assertThat(responses.findById(responseId).orElseThrow().getUserId()).isNull();
		// 미리 채운 제출 내역 3건·내 폼함 4개 그대로다. 실제 폼은 들어가지 않는다.
		mockMvc.perform(get("/me/responses").session(trial.session())).andExpect(jsonPath("$.length()").value(3));
		mockMvc.perform(get("/me/forms").session(trial.session())).andExpect(jsonPath("$.length()").value(4));
		expectTrialLimit(mockMvc.perform(post("/me/saved-forms").session(trial.session())
			.with(csrfToken())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"form_id\":\"" + realForm + "\"}")), "saved_form");
		expectTrialLimit(mockMvc.perform(put("/me/forms/" + realForm + "/response-draft").session(trial.session())
			.with(csrfToken())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"form_version\":1,\"answers\":[]}")), "saved_form");
	}

	@Test
	void 체험_사용자는_파일을_올릴_수_없고_응답자_파일_첨부를_켤_수_없다() throws Exception {
		Trial trial = startTrial();
		MockMultipartFile file = new MockMultipartFile("file", "a.txt", "text/plain", "가상".getBytes());

		expectTrialLimit(mockMvc.perform(multipart("/forms/" + trial.formId() + "/attachments").file(file)
			.session(trial.session())
			.with(csrfToken())), "uploads");

		MockMultipartFile data = new MockMultipartFile("data", "", "application/json", SAMPLE_ANSWERS.getBytes());
		MockMultipartFile answerFile = new MockMultipartFile("files", "a.txt", "text/plain", "가상".getBytes());
		expectTrialLimit(mockMvc.perform(multipart("/forms/" + trial.formId() + "/responses").file(data)
			.file(answerFile)
			.param("file_question_ids", "q7")
			.session(trial.session())
			.with(csrfToken())), "uploads");

		// SampleForms.unbranched()에는 응답자 파일 첨부를 켠 문항이 있다.
		Map<String, Object> withFiles = SampleForms.unbranched();
		expectTrialLimit(mockMvc.perform(post("/forms").session(trial.session())
			.with(csrfToken())
			.contentType(MediaType.APPLICATION_JSON)
			.content(JSON.writeValueAsString(withFiles))), "uploads");
		assertThat(forms.countByOwnerId(trial.userId())).isEqualTo(1);
	}

	@Test
	void 체험_사용자의_폼은_예시_폼을_포함해_3개까지이고_배포해도_공유_링크와_QR이_없다() throws Exception {
		Trial trial = startTrial();
		String definition = trialDefinition();

		UUID second = UUID.fromString(body(mockMvc.perform(post("/forms").session(trial.session())
			.with(csrfToken())
			.contentType(MediaType.APPLICATION_JSON)
			.content(definition)).andExpect(status().isCreated())).get("form_id").asString());
		mockMvc.perform(post("/forms/" + trial.formId() + "/copy").session(trial.session()).with(csrfToken()))
			.andExpect(status().isCreated());
		expectTrialLimit(mockMvc.perform(post("/forms").session(trial.session())
			.with(csrfToken())
			.contentType(MediaType.APPLICATION_JSON)
			.content(definition)), "forms");
		expectTrialLimit(mockMvc.perform(post("/forms/" + trial.formId() + "/copy").session(trial.session())
			.with(csrfToken())), "forms");

		mockMvc.perform(patch("/forms/" + second).session(trial.session())
			.with(csrfToken())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"status\":\"open\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("open"))
			.andExpect(jsonPath("$.definition_version").value(1))
			.andExpect(jsonPath("$.share_url").doesNotExist());
		assertThat(forms.findById(second).orElseThrow().getSlug()).isNull();
		mockMvc.perform(get("/forms/" + second + "/qr").session(trial.session()))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").value("not_open"));
	}

	@Test
	void 체험_폼은_제출_응답_30건까지_받는다() throws Exception {
		Trial trial = startTrial();
		for (int i = 12; i < 30; i++) {
			submit(trial.formId(), SAMPLE_ANSWERS, trial.session()).andExpect(status().isCreated());
		}

		expectTrialLimit(submit(trial.formId(), SAMPLE_ANSWERS, trial.session()), "responses");
		assertThat(responses.countAllSubmitted(trial.formId())).isEqualTo(30);
	}

	@Test
	void 체험_사용자에게는_사이트_마감_알림만_만들고_메일은_보내지_않는다() throws Exception {
		Trial trial = startTrial();
		mockMvc.perform(patch("/forms/" + trial.formId()).session(trial.session())
			.with(csrfToken())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"deadline\":\"" + clock.instant().plus(Duration.ofHours(2)) + "\"}"))
			.andExpect(status().isOk());
		mockMvc.perform(post("/me/saved-forms").session(trial.session())
			.with(csrfToken())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"form_id\":\"" + trial.formId() + "\"}")).andExpect(status().isCreated());

		reminders.run();

		// 미리 채운 작성 중 폼(마감 20시간 뒤)의 알림도 함께 생긴다.
		JsonNode notified = body(mockMvc.perform(get("/me/notifications").session(trial.session())));
		List<String> formIds = new ArrayList<>();
		notified.forEach(item -> formIds.add(item.get("form_id").asString()));
		assertThat(formIds).hasSize(2).contains(trial.formId().toString());
		verify(mailer, never()).send(any());
	}

	@Test
	void 마지막_요청_24시간_뒤_체험_데이터를_모두_지우고_실제_데이터는_그대로_둔다() throws Exception {
		Trial trial = startTrial();
		UUID google = googleUser();
		UUID realForm = realOpenForm(google);
		submit(realForm, REAL_ANSWERS, user(google.toString())).andExpect(status().isCreated());
		submit(realForm, REAL_ANSWERS, trial.session()).andExpect(status().isCreated());
		// 체험 사용자의 데이터: 본인 응답(내 폼함·이력), 프로필, 새 초안 폼.
		submit(trial.formId(), SAMPLE_ANSWERS, trial.session()).andExpect(status().isCreated());
		mockMvc.perform(post("/me/profiles").session(trial.session())
			.with(csrfToken())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"label\":\"학교\",\"personal_info\":{\"name\":\"김예시\"}}")).andExpect(status().isCreated());
		mockMvc.perform(post("/forms").session(trial.session())
			.with(csrfToken())
			.contentType(MediaType.APPLICATION_JSON)
			.content(trialDefinition())).andExpect(status().isCreated());
		UUID hostId = jdbc.queryForObject("select user_id from users where oauth_subject = ?", UUID.class,
				User.hostSubject(trial.userId()));
		List<UUID> trialForms = jdbc.queryForList("select form_id from forms where owner_id in (?, ?)", UUID.class,
				trial.userId(), hostId);
		long realResponsesBefore = responses.countSubmittedNotDeleted(realForm);
		// 첨부·평가 삭제가 실제로 지우는지 보려고 체험 폼에 행을 넣어 둔다.
		insertAttachment(trial.formId());
		insertRating(trial.formId(), responses.findSubmittedNotDeletedByFormId(trial.formId()).get(0).getId());
		assertThat(rows("attachments", "form_id", trial.formId())).hasSize(1);
		assertThat(rows("experience_ratings", "form_id", trial.formId())).hasSize(1);

		// 23시간 59분 뒤에는 남는다. 그사이 요청이 없었다.
		clock.advance(Duration.ofHours(23).plusMinutes(59));
		assertThat(cleanup.run()).isZero();
		assertThat(users.existsById(trial.userId())).isTrue();

		clock.advance(Duration.ofMinutes(2));
		assertThat(cleanup.run()).isEqualTo(1);
		assertThat(cleanup.run()).isZero();

		assertThat(users.existsById(trial.userId())).isFalse();
		assertThat(users.existsById(hostId)).isFalse();
		// 예시 동아리 지원서와 새 초안 폼, 예시 제작자의 내 폼함 예시 폼 4개.
		assertThat(trialForms).hasSize(6);
		for (UUID form : trialForms) {
			for (String table : List.of("forms", "form_versions", "responses", "saved_forms", "notifications",
					"attachments", "experience_ratings")) {
				Integer left = jdbc.queryForObject("select count(*) from " + table + " where form_id = ?", Integer.class,
						form);
				assertThat(left).as(table).isZero();
			}
		}
		for (String table : List.of("profiles", "saved_forms", "notifications", "responses")) {
			Integer left = jdbc.queryForObject("select count(*) from " + table + " where user_id = ?", Integer.class,
					trial.userId());
			assertThat(left).as(table).isZero();
		}
		mockMvc.perform(get("/forms/" + trial.formId())).andExpect(status().isNotFound());

		// 실제 사용자와 실제 폼의 결과는 그대로다. 체험 사용자가 실제 폼에 낸 응답은 처음부터 비로그인 응답이다.
		assertThat(users.existsById(google)).isTrue();
		assertThat(responses.countSubmittedNotDeleted(realForm)).isEqualTo(realResponsesBefore).isEqualTo(2);
		assertThat(responses.findSubmittedNotDeletedByFormId(realForm)).extracting(Response::getStatus)
			.containsOnly(ResponseStatus.SUBMITTED);
	}

	@Test
	void 요청이_이어지면_마지막_요청부터_24시간을_센다() throws Exception {
		Trial trial = startTrial();

		clock.advance(Duration.ofHours(20));
		mockMvc.perform(get("/me").session(trial.session())).andExpect(status().isOk());
		clock.advance(Duration.ofHours(20));

		assertThat(cleanup.run()).isZero();
		assertThat(users.existsById(trial.userId())).isTrue();
		// 예시 제작자도 따로 지워지지 않아 미리 채운 내 폼함이 그대로다.
		mockMvc.perform(get("/me/forms").session(trial.session())).andExpect(jsonPath("$.length()").value(4));
	}

	@Test
	void Google_로그인_세션에서는_체험을_시작할_수_없다() throws Exception {
		UUID google = googleUser();
		Integer guestsBefore = jdbc.queryForObject("select count(*) from users where oauth_provider = 'guest'",
				Integer.class);

		mockMvc.perform(post("/trial").with(user(google.toString())).with(csrfToken()))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.error").value("forbidden"));

		assertThat(jdbc.queryForObject("select count(*) from users where oauth_provider = 'guest'", Integer.class))
			.isEqualTo(guestsBefore);
		mockMvc.perform(get("/me").with(user(google.toString())))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.user_id").value(google.toString()));
	}

	@Test
	void 공개_조회만_해도_활동으로_세어_삭제가_늦춰진다() throws Exception {
		Trial trial = startTrial();

		clock.advance(Duration.ofHours(20));
		mockMvc.perform(get("/trial").session(trial.session())).andExpect(jsonPath("$.active").value(true));
		clock.advance(Duration.ofHours(20));
		assertThat(cleanup.run()).isZero();

		mockMvc.perform(get("/forms/" + trial.formId()).session(trial.session())).andExpect(status().isOk());
		clock.advance(Duration.ofHours(20));
		assertThat(cleanup.run()).isZero();
		assertThat(users.existsById(trial.userId())).isTrue();
	}

	@Test
	void 지워진_체험_사용자의_세션은_체험_중이_아니다() throws Exception {
		Trial trial = startTrial();

		clock.advance(Duration.ofHours(25));
		assertThat(cleanup.run()).isEqualTo(1);

		mockMvc.perform(get("/trial").session(trial.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.enabled").value(true))
			.andExpect(jsonPath("$.active").value(false));
		mockMvc.perform(get("/forms/" + trial.formId()).session(trial.session())).andExpect(status().isNotFound());
	}

	@Test
	void Google_사용자_ID로_삭제를_불러도_아무것도_지우지_않는다() throws Exception {
		UUID google = googleUser();
		UUID realForm = realOpenForm(google);
		submit(realForm, REAL_ANSWERS, user(google.toString())).andExpect(status().isCreated());
		mockMvc.perform(post("/me/profiles").with(user(google.toString()))
			.with(csrfToken())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"label\":\"학교\",\"personal_info\":{\"name\":\"김가상\"}}")).andExpect(status().isCreated());
		UUID responseId = jdbc.queryForObject("select response_id from responses where form_id = ?", UUID.class, realForm);
		jdbc.update("insert into notifications (notification_id, user_id, form_id, type, read, created_at) values (?, ?, ?, 'deadline', false, ?)",
				UUID.randomUUID(), google, realForm, java.sql.Timestamp.from(clock.instant()));
		insertRating(realForm, responseId);
		insertAttachment(realForm);
		Map<String, List<String>> before = new java.util.LinkedHashMap<>();
		before.put("users", rows("users", "user_id", google));
		before.put("responses", rows("responses", "form_id", realForm));
		before.put("profiles", rows("profiles", "user_id", google));
		before.put("saved_forms", rows("saved_forms", "user_id", google));
		before.put("notifications", rows("notifications", "user_id", google));
		before.put("experience_ratings", rows("experience_ratings", "form_id", realForm));
		before.put("attachments", rows("attachments", "form_id", realForm));
		before.put("forms", rows("forms", "form_id", realForm));
		assertThat(before.values()).allSatisfy(table -> assertThat(table).hasSize(1));
		assertThat(before.get("responses").get(0)).contains("\"user_id\":\"" + google + "\"").contains("김가상");

		assertThat(purger.purge(google, clock.instant().plus(Duration.ofDays(365)))).isFalse();

		Map<String, List<String>> after = new java.util.LinkedHashMap<>();
		after.put("users", rows("users", "user_id", google));
		after.put("responses", rows("responses", "form_id", realForm));
		after.put("profiles", rows("profiles", "user_id", google));
		after.put("saved_forms", rows("saved_forms", "user_id", google));
		after.put("notifications", rows("notifications", "user_id", google));
		after.put("experience_ratings", rows("experience_ratings", "form_id", realForm));
		after.put("attachments", rows("attachments", "form_id", realForm));
		after.put("forms", rows("forms", "form_id", realForm));
		assertThat(after).isEqualTo(before);
	}

}

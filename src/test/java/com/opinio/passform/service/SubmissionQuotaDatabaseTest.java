package com.opinio.passform.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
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
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.opinio.passform.domain.attachment.Attachment;
import com.opinio.passform.repository.AttachmentRepository;
import com.opinio.passform.repository.ResponseRepository;
import com.opinio.passform.repository.UserRepository;
import com.opinio.passform.support.DatabaseTest;
import com.opinio.passform.support.MemoryFileStorage;
import com.opinio.passform.support.SampleForms;
import com.opinio.passform.support.TestData;

import tools.jackson.databind.json.JsonMapper;

// #183: 파일 없는 제출은 저장 뒤 사용량을 전체 다시 세지 않고 usedBefore - 초안 바이트 + 이번 응답 바이트로 판정한다.
// 그 값이 전체 다시 센 usedBytes와 같은지, 한도 경계(AC65)가 제출 경로에서 그대로인지 실제 Postgres로 본다.
// 설정은 ResponseFileApiTest와 같게 두어 시험 문맥을 함께 쓴다.
@Import(MemoryFileStorage.Config.class)
class SubmissionQuotaDatabaseTest extends DatabaseTest {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private static final long LIMIT = StorageQuotaService.LIMIT_BYTES;

	private static final byte[] PDF = "%PDF-1.7 가상 문서".getBytes(StandardCharsets.UTF_8);

	private static final List<Map<String, Object>> ANSWERS = List.of(Map.of("question_id", "q1", "value", "1학년"),
			Map.of("question_id", "q2", "value", "홍길동"));

	@Autowired
	private WebApplicationContext context;

	@Autowired
	private MemoryFileStorage storage;

	@Autowired
	private UserRepository users;

	@Autowired
	private AttachmentRepository attachments;

	@Autowired
	private ResponseRepository responses;

	@Autowired
	private JdbcTemplate jdbc;

	@MockitoSpyBean
	private StorageQuotaService quota;

	private MockMvc mockMvc;

	private UUID owner;

	private UUID respondent;

	private UUID formId;

	@BeforeEach
	void setUp() throws Exception {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		storage.reset();
		owner = users.save(TestData.newUser()).getId();
		respondent = users.save(TestData.newUser()).getId();
		formId = openForm();
	}

	// 커밋을 보는 테스트라 행이 남는다. DB 전체 행 수를 세는 다른 테스트에 영향을 주지 않게 지운다.
	@AfterEach
	void removeCommittedRows() {
		jdbc.update("delete from attachments");
		jdbc.update("delete from responses");
	}

	@Test
	void 비로그인_제출_뒤_사용량은_전_사용량과_이번_응답_바이트의_합이다() throws Exception {
		long before = quota.usedBytes(owner);

		UUID responseId = created(submit(null, body(null)));

		long added = attachments.submittedResponseBytes(owner, responseId);
		assertThat(added).isPositive();
		assertThat(quota.usedBytes(owner)).isEqualTo(before + added);
	}

	@Test
	void 제작자_본인_초안을_제출하면_초안_바이트를_빼고_응답_바이트를_더한다() throws Exception {
		UUID draftId = saveDraft(owner);
		long before = quota.usedBytes(owner);
		long draft = attachments.draftResponseBytes(owner, draftId);
		assertThat(draft).isPositive();

		UUID responseId = created(submit(owner, body(draftId)));

		assertThat(responseId).isEqualTo(draftId);
		long added = attachments.submittedResponseBytes(owner, responseId);
		assertThat(quota.usedBytes(owner)).isEqualTo(before - draft + added);
	}

	@Test
	void 다른_사용자의_초안은_제작자_사용량에서_빼지_않고_응답자_사용량에서_빠진다() throws Exception {
		UUID draftId = saveDraft(respondent);
		long ownerBefore = quota.usedBytes(owner);
		long respondentBefore = quota.usedBytes(respondent);
		long respondentDraft = attachments.draftResponseBytes(respondent, draftId);
		assertThat(attachments.draftResponseBytes(owner, draftId)).isZero();
		assertThat(respondentDraft).isPositive();

		UUID responseId = created(submit(respondent, body(draftId)));

		assertThat(quota.usedBytes(owner)).isEqualTo(ownerBefore + attachments.submittedResponseBytes(owner, responseId));
		assertThat(quota.usedBytes(respondent)).isEqualTo(respondentBefore - respondentDraft);
	}

	@Test
	void 첨부가_있는_응답도_응답_바이트_식이_전체_사용량과_맞는다() throws Exception {
		long before = quota.usedBytes(owner);
		var request = multipart("/forms/" + formId + "/responses");
		request.file(new MockMultipartFile("data", "", MediaType.APPLICATION_JSON_VALUE, JSON.writeValueAsBytes(body(null))));
		request.file(new MockMultipartFile("files", "제출.pdf", "text/plain", PDF));
		request.param("file_question_ids", "q5");

		UUID responseId = created(perform(request, respondent));

		long added = attachments.submittedResponseBytes(owner, responseId);
		assertThat(added).isGreaterThan(PDF.length);
		assertThat(quota.usedBytes(owner)).isEqualTo(before + added);
	}

	@Test
	void AC65_제출로_정확히_500MB가_되면_허용하고_그다음_제출은_409이고_아무것도_바뀌지_않는다() throws Exception {
		long cost = submissionCost();
		fillUsageTo(LIMIT - cost);
		long count = submittedCount();

		created(submit(null, body(null)));
		assertThat(quota.usedBytes(owner)).isEqualTo(LIMIT);

		assertQuotaExceeded(submit(null, body(null)));
		assertThat(quota.usedBytes(owner)).isEqualTo(LIMIT);
		assertThat(submittedCount()).isEqualTo(count + 1);
	}

	@Test
	void AC65_제출로_1바이트라도_넘으면_409이고_사용량과_응답_수가_그대로다() throws Exception {
		long cost = submissionCost();
		fillUsageTo(LIMIT - cost + 1);
		long count = submittedCount();
		UUID draftId = saveDraft(respondent);

		assertQuotaExceeded(submit(respondent, body(draftId)));

		assertThat(quota.usedBytes(owner)).isEqualTo(LIMIT - cost + 1);
		assertThat(submittedCount()).isEqualTo(count);
		// 용량 부족으로 실패한 제출은 서버 초안을 보존한다(SPEC 5절).
		assertThat(attachments.draftResponseBytes(respondent, draftId)).isPositive();
	}

	// 같은 답의 비로그인 제출 한 건이 제작자 사용량에 더하는 바이트.
	private long submissionCost() throws Exception {
		long before = quota.usedBytes(owner);
		created(submit(null, body(null)));
		return quota.usedBytes(owner) - before;
	}

	// 받은 제출 응답 하나에 큰 첨부 행을 붙여 사용량을 맞춘다(AttachmentApiTest와 같은 방식).
	private void fillUsageTo(long target) {
		var filler = responses.save(TestData.submitted(formId, null, 1, TestData.NOW));
		long remaining = target - quota.usedBytes(owner);
		assertThat(remaining).isPositive();
		attachments.save(new Attachment(formId, filler.getId(), "q1", "채움.zip", "application/zip", remaining,
				"filler/" + UUID.randomUUID(), TestData.NOW));
		assertThat(quota.usedBytes(owner)).isEqualTo(target);
	}

	private long submittedCount() {
		return responses.countSubmittedNotDeleted(formId);
	}

	private UUID openForm() throws Exception {
		MockHttpServletResponse created = perform(post("/forms").contentType(MediaType.APPLICATION_JSON)
			.content(JSON.writeValueAsString(SampleForms.unbranched())), owner);
		String id = JSON.readTree(created.getContentAsByteArray()).get("form_id").asString();
		assertThat(perform(patch("/forms/" + id).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"open\"}"),
				owner)
			.getStatus()).isEqualTo(200);
		return UUID.fromString(id);
	}

	private UUID saveDraft(UUID actor) throws Exception {
		MockHttpServletResponse saved = perform(put("/me/forms/" + formId + "/response-draft")
			.contentType(MediaType.APPLICATION_JSON)
			.content(JSON.writeValueAsString(Map.of("form_version", 1, "answers", ANSWERS))), actor);
		assertThat(saved.getStatus()).isIn(200, 201);
		return UUID.fromString(JSON.readTree(saved.getContentAsByteArray()).get("response_id").asString());
	}

	private Map<String, Object> body(UUID draftId) {
		Map<String, Object> body = new HashMap<>(Map.of("form_version", 1, "answers", ANSWERS, "consent_agreed", true));
		if (draftId != null) {
			body.put("draft_response_id", draftId.toString());
		}
		return body;
	}

	private MockHttpServletResponse submit(UUID actor, Map<String, Object> body) throws Exception {
		return perform(post("/forms/" + formId + "/responses").contentType(MediaType.APPLICATION_JSON)
			.content(JSON.writeValueAsString(body)), actor);
	}

	private MockHttpServletResponse perform(AbstractMockHttpServletRequestBuilder<?> request, UUID actor) throws Exception {
		if (actor != null) {
			request.with(user(actor.toString()));
		}
		return mockMvc.perform(request.with(csrf())).andReturn().getResponse();
	}

	private static UUID created(MockHttpServletResponse response) throws Exception {
		assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(201);
		return UUID.fromString(JSON.readTree(response.getContentAsByteArray()).get("response_id").asString());
	}

	private static void assertQuotaExceeded(MockHttpServletResponse response) throws Exception {
		assertThat(response.getStatus()).isEqualTo(409);
		assertThat(JSON.readTree(response.getContentAsByteArray()).get("error").asString())
			.isEqualTo("storage_quota_exceeded");
	}

}

package com.opinio.passform.controller;

import static com.opinio.passform.support.TestData.NOW;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.opinio.passform.domain.form.Form;
import com.opinio.passform.domain.form.FormStatus;
import com.opinio.passform.domain.form.FormVersion;
import com.opinio.passform.domain.user.Profile;
import com.opinio.passform.repository.FormRepository;
import com.opinio.passform.repository.FormVersionRepository;
import com.opinio.passform.repository.ProfileRepository;
import com.opinio.passform.repository.UserRepository;
import com.opinio.passform.support.DatabaseTest;
import com.opinio.passform.support.SampleForms;
import com.opinio.passform.support.TestData;

import jakarta.persistence.EntityManager;

// 제작자가 본인 학과로 확인한(profile_key: department) 학과 형식 문항은 자동채우기에서 프로필의 학과 값을 제안받는다(AC6).
// 본인 정보로 확인하지 않은 학과 형식 문항(q3의 학번처럼 profile_key: null)은 unfilled다.
@Transactional
class DepartmentAutofillApiTest extends DatabaseTest {

	private static final String DEFINITION = """
			{
			  "title": "가상 신청", "note": "", "deadline": null,
			  "settings": {"editable": false, "cancellable": false, "response_limit": null,
			    "display": {"default_mode": "all_questions"}},
			  "payment_link": null, "consent_template_id": "consent_default", "note_attachments": [],
			  "sections": [{"section_id": "s1", "title": "기본", "questions": [
			    {"question_id": "q1", "question_note": "학과", "question_type": "short_answer", "options": [],
			     "required": true, "input_format": {"kind": "department"}, "profile_key": "department"},
			    {"question_id": "q2", "question_note": "학과", "question_type": "short_answer", "options": [],
			     "required": false, "input_format": {"kind": "department"}, "profile_key": "department"},
			    {"question_id": "q3", "question_note": "학번", "question_type": "short_answer", "options": [],
			     "required": false, "input_format": {"kind": "student_id"}, "profile_key": null}
			  ]}]
			}
			""";

	@Autowired
	private WebApplicationContext context;

	@Autowired
	private UserRepository users;

	@Autowired
	private ProfileRepository profiles;

	@Autowired
	private FormRepository forms;

	@Autowired
	private FormVersionRepository formVersions;

	@Autowired
	private EntityManager entityManager;

	private MockMvc mockMvc;

	private UUID me;

	private Form form;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		me = users.saveAndFlush(TestData.newUser()).getId();
		UUID owner = users.saveAndFlush(TestData.newUser()).getId();
		form = new Form(owner, SampleForms.parse(DEFINITION), NOW);
		ReflectionTestUtils.setField(form, "status", FormStatus.OPEN);
		ReflectionTestUtils.setField(form, "definitionVersion", 1);
		forms.saveAndFlush(form);
		formVersions.saveAndFlush(new FormVersion(form.getId(), 1, SampleForms.parse(DEFINITION), NOW));
	}

	private ResultActions autofill(UUID profileId) throws Exception {
		return mockMvc.perform(post("/forms/" + form.getId() + "/autofill").with(user(me.toString()))
			.with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"profile_id\":\"" + profileId + "\"}"));
	}

	@Test
	void autofill_본인_학과로_확인한_학과_형식_문항_둘_모두_프로필_학과_값을_제안받는다() throws Exception {
		Profile profile = profiles.saveAndFlush(
				new Profile(me, "학교", Map.of("name", "김가상", "student_id", "20260001", "department", "소프트웨어학과"), NOW));
		entityManager.clear();

		autofill(profile.getId()).andExpect(status().isOk()).andExpect(content().json("""
				{"answers":[{"question_id":"q1","value":"소프트웨어학과"},{"question_id":"q2","value":"소프트웨어학과"}],
				 "unfilled":["q3"]}
				""", JsonCompareMode.STRICT));
	}

	@Test
	void autofill_학과_값이_없는_프로필이면_학과_문항은_unfilled다() throws Exception {
		Profile profile = profiles.saveAndFlush(new Profile(me, "개인", Map.of("name", "김가상"), NOW));
		entityManager.clear();

		autofill(profile.getId()).andExpect(status().isOk()).andExpect(content().json("""
				{"answers":[], "unfilled":["q1","q2","q3"]}
				""", JsonCompareMode.STRICT));
	}

}

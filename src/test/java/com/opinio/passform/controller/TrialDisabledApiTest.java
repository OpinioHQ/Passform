package com.opinio.passform.controller;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.opinio.passform.domain.user.User;
import com.opinio.passform.repository.UserRepository;
import com.opinio.passform.service.CurrentUserService;
import com.opinio.passform.support.DatabaseTest;
import com.opinio.passform.support.TestData;

// 체험 스위치(passform.guest-trial.enabled)가 꺼진 기본 서버(SPEC 4절, AC96).
// 체험 시작은 404이고, 켜져 있을 때 만든 체험 세션도 로그인으로 보지 않는다.
// 기본값은 꺼짐이지만, 로컬 .env에서 켜 둔 개발자 PC에서도 같은 결과가 나오게 명시한다.
@TestPropertySource(properties = "passform.guest-trial.enabled=false")
class TrialDisabledApiTest extends DatabaseTest {

	@Autowired
	private WebApplicationContext context;

	@Autowired
	private UserRepository users;

	@Autowired
	private JdbcTemplate jdbc;

	private MockMvc mockMvc;

	private UUID guestId;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		guestId = users.saveAndFlush(User.guest(UUID.randomUUID().toString(), TestData.NOW)).getId();
	}

	@AfterEach
	void cleanUp() {
		jdbc.update("delete from users where user_id = ?", guestId);
	}

	@Test
	void 꺼져_있으면_체험_시작은_404이고_조회는_enabled_false다() throws Exception {
		mockMvc.perform(post("/trial").with(csrf()))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("not_found"));
		mockMvc.perform(get("/trial"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.enabled").value(false))
			.andExpect(jsonPath("$.active").value(false));
	}

	@Test
	void 꺼지면_이미_만든_체험_세션도_쓰지_못한다() throws Exception {
		var trialSession = authentication(CurrentUserService.trialAuthentication(guestId));

		mockMvc.perform(get("/me").with(trialSession)).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/me/created-forms").with(trialSession)).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/trial").with(trialSession)).andExpect(jsonPath("$.active").value(false));
		// 공개 API에서는 비로그인과 같다.
		mockMvc.perform(get("/forms/" + UUID.randomUUID()).with(trialSession)).andExpect(status().isNotFound());
	}

}

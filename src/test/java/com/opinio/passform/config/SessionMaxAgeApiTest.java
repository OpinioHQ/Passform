package com.opinio.passform.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.opinio.passform.mail.ReminderMailer;
import com.opinio.passform.repository.UserRepository;
import com.opinio.passform.service.TrialCleanupService;
import com.opinio.passform.support.DatabaseTest;
import com.opinio.passform.support.GuardContextTest;
import com.opinio.passform.support.GuardContextTest.MovableClock;
import com.opinio.passform.support.TestData;

import jakarta.servlet.Filter;
import jakarta.servlet.http.Cookie;

// Google 로그인 세션의 절대 만료(사람 결정, #211): 로그인한 지 24시간이 지나면 다음 요청에서 세션을 끝내 비로그인으로 처리한다.
// 등록된 필터를 Spring Security 앞에 붙여(실제 순서와 같다) 앞으로 돌릴 수 있는 시계로 본다. 체험 세션은 대상이 아니다.
// TrialApiTest와 같은 문맥이다(같은 속성·시계·모의 메일). 이 문맥에서는 MockMvc csrf()를 쓰지 않는다(GuardContextTest 주석).
@TestPropertySource(properties = { "passform.guest-trial.enabled=true", "spring.datasource.hikari.maximum-pool-size=4" })
@Import(GuardContextTest.Clocks.class)
class SessionMaxAgeApiTest extends DatabaseTest {

	private static final String TOKEN = "session-test-token";

	@MockitoBean
	private ReminderMailer mailer;

	@Autowired
	private WebApplicationContext context;

	@Autowired
	private MovableClock clock;

	@Autowired
	private UserRepository users;

	@Autowired
	private TrialCleanupService cleanup;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private FilterRegistrationBean<SessionMaxAgeFilter> sessionMaxAgeFilter;

	private MockMvc mockMvc;

	private final List<UUID> googleUsers = new ArrayList<>();

	@BeforeEach
	void setUp() {
		Filter filter = sessionMaxAgeFilter.getFilter();
		mockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(filter).apply(springSecurity()).build();
	}

	@AfterEach
	void cleanUp() {
		clock.advance(Duration.ofHours(25));
		cleanup.run();
		for (UUID user : googleUsers) {
			jdbc.update("delete from users where user_id = ?", user);
		}
	}

	// 실제 Google 로그인처럼 세션에 보안 문맥만 저장한다(LogoutApiTest와 같다). 로그인 시각 속성은 아직 없다.
	private MockHttpSession googleSession() {
		UUID userId = users.saveAndFlush(TestData.newUser()).getId();
		googleUsers.add(userId);
		MockHttpSession session = new MockHttpSession();
		session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, new SecurityContextImpl(
				UsernamePasswordAuthenticationToken.authenticated(userId.toString(), null, List.of())));
		return session;
	}

	@Test
	void 로그인_시각이_없는_Google_로그인_세션은_지금_시각을_넣고_요청이_성공한다() throws Exception {
		MockHttpSession session = googleSession();
		Instant now = clock.instant();

		mockMvc.perform(get("/me").session(session)).andExpect(status().isOk());

		assertThat(session.getAttribute(SessionMaxAgeFilter.LOGIN_AT)).isEqualTo(now);
		assertThat(session.isInvalid()).isFalse();
	}

	@Test
	void 로그인한_지_23시간_59분이면_그대로_쓴다() throws Exception {
		MockHttpSession session = googleSession();
		mockMvc.perform(get("/me").session(session)).andExpect(status().isOk());
		Object loginAt = session.getAttribute(SessionMaxAgeFilter.LOGIN_AT);

		clock.advance(Duration.ofHours(23).plusMinutes(59));
		mockMvc.perform(get("/me").session(session)).andExpect(status().isOk());

		assertThat(session.isInvalid()).isFalse();
		// 계속 써도 로그인 시각은 처음 값 그대로다(절대 만료).
		assertThat(session.getAttribute(SessionMaxAgeFilter.LOGIN_AT)).isEqualTo(loginAt);
	}

	@Test
	void 로그인한_지_24시간이면_다음_요청에서_세션을_끝내고_로그인_필요_API는_401이다() throws Exception {
		MockHttpSession session = googleSession();
		mockMvc.perform(get("/me").session(session)).andExpect(status().isOk());

		clock.advance(Duration.ofHours(24));
		mockMvc.perform(get("/me").session(session)).andExpect(status().isUnauthorized());

		assertThat(session.isInvalid()).isTrue();
	}

	@Test
	void 만료된_세션으로_부른_공개_API는_비로그인으로_동작한다() throws Exception {
		MockHttpSession session = googleSession();
		mockMvc.perform(get("/me").session(session)).andExpect(status().isOk());

		clock.advance(Duration.ofHours(24));
		mockMvc.perform(get("/trial").session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.enabled").value(true))
			.andExpect(jsonPath("$.active").value(false));

		assertThat(session.isInvalid()).isTrue();
	}

	@Test
	void 비로그인_요청에는_세션을_만들지_않는다() throws Exception {
		MvcResult result = mockMvc.perform(get("/trial")).andExpect(status().isOk()).andReturn();

		assertThat(result.getRequest().getSession(false)).isNull();
	}

	@Test
	void 인증_정보가_없는_세션에는_로그인_시각을_넣지_않는다() throws Exception {
		MockHttpSession session = new MockHttpSession();

		mockMvc.perform(get("/trial").session(session)).andExpect(status().isOk());

		assertThat(session.getAttribute(SessionMaxAgeFilter.LOGIN_AT)).isNull();
		assertThat(session.isInvalid()).isFalse();
	}

	@Test
	void 체험_세션은_24시간이_지나도_끝내지_않는다() throws Exception {
		MvcResult started = mockMvc.perform(post("/trial").with(request -> {
			request.setCookies(new Cookie("XSRF-TOKEN", TOKEN));
			request.addHeader("X-XSRF-TOKEN", TOKEN);
			return request;
		}).session(new MockHttpSession())).andExpect(status().isCreated()).andReturn();
		MockHttpSession trial = (MockHttpSession) started.getRequest().getSession(false);
		mockMvc.perform(get("/me").session(trial)).andExpect(status().isOk());

		clock.advance(Duration.ofHours(25));
		mockMvc.perform(get("/me").session(trial)).andExpect(status().isOk());

		assertThat(trial.isInvalid()).isFalse();
		assertThat(trial.getAttribute(SessionMaxAgeFilter.LOGIN_AT)).isNull();
	}

}

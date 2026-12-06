package com.opinio.passform.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.catalina.Context;
import org.apache.catalina.Manager;
import org.apache.catalina.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.tomcat.TomcatWebServer;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.boot.web.servlet.DelegatingFilterProxyRegistrationBean;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.opinio.passform.mail.ReminderMailer;
import com.opinio.passform.repository.UserRepository;
import com.opinio.passform.service.TrialCleanupService;
import com.opinio.passform.support.DatabaseTest;
import com.opinio.passform.support.GuardContextTest;
import com.opinio.passform.support.GuardContextTest.MovableClock;
import com.opinio.passform.support.TestData;

import jakarta.servlet.ServletContext;

// 세션 유지 시간(사람 결정, #211)이 실제 Tomcat에 걸리는지 본다: 전역 유휴 12시간, 체험 세션 유휴 24시간,
// 등록한 절대 만료 필터가 Spring Security보다 먼저 돈다. TrialApiTest와 같은 문맥이다(MockMvc csrf()를 쓰지 않는다).
@TestPropertySource(properties = { "passform.guest-trial.enabled=true", "spring.datasource.hikari.maximum-pool-size=4" })
@Import(GuardContextTest.Clocks.class)
class SessionTimeoutRealServerTest extends DatabaseTest {

	private static final Pattern COOKIE = Pattern.compile("(XSRF-TOKEN|JSESSIONID)=([^;]+)");

	@MockitoBean
	private ReminderMailer mailer;

	@Value("${local.server.port}")
	private int port;

	@Autowired
	private ServletContext servletContext;

	@Autowired
	private ServletWebServerApplicationContext context;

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

	@Autowired
	private List<FilterRegistrationBean<?>> filters;

	@Autowired
	private DelegatingFilterProxyRegistrationBean securityFilterChain;

	private final HttpClient client = HttpClient.newHttpClient();

	private UUID googleUser;

	@AfterEach
	void cleanUp() {
		// 체험 시작 횟수의 1분·하루 창과 체험 데이터를 다음 시험으로 넘기지 않는다(TrialStartRateLimitRealServerTest와 같다).
		clock.advance(Duration.ofHours(25));
		cleanup.run();
		if (googleUser != null) {
			jdbc.update("delete from users where user_id = ?", googleUser);
		}
	}

	private Manager sessions() {
		TomcatWebServer server = (TomcatWebServer) context.getWebServer();
		return ((Context) server.getTomcat().getHost().findChildren()[0]).getManager();
	}

	private HttpResponse<String> send(String path, String cookies) throws Exception {
		HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET();
		if (cookies != null) {
			request.header("Cookie", cookies);
		}
		return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
	}

	private static String cookie(HttpResponse<?> response, String name) {
		return response.headers()
			.allValues("Set-Cookie")
			.stream()
			.map(COOKIE::matcher)
			.filter(Matcher::lookingAt)
			.filter(matcher -> matcher.group(1).equals(name))
			.map(matcher -> matcher.group(2))
			.findFirst()
			.orElseThrow();
	}

	@Test
	void 전역_세션_유휴_시간은_12시간이고_절대_만료는_24시간이다() {
		assertThat(servletContext.getSessionTimeout()).isEqualTo((int) Duration.ofHours(12).toMinutes());
		assertThat(sessionMaxAgeFilter.getFilter().maxAge()).isEqualTo(Duration.ofHours(24));
	}

	@Test
	void 절대_만료_필터는_guard_필터보다_뒤_Spring_Security보다_앞에서_돈다() {
		assertThat(filters)
			.filteredOn(registration -> registration.getFilter().getClass().getPackageName().endsWith(".guard"))
			.isNotEmpty()
			.allSatisfy(guard -> assertThat(guard.getOrder()).isLessThan(sessionMaxAgeFilter.getOrder()));
		assertThat(sessionMaxAgeFilter.getOrder()).isLessThan(securityFilterChain.getOrder());
	}

	@Test
	void 체험을_시작한_세션의_유휴_시간은_여전히_24시간이다() throws Exception {
		String token = cookie(send("/health", null), "XSRF-TOKEN");
		HttpResponse<String> started = client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/trial"))
			.header("Cookie", "XSRF-TOKEN=" + token)
			.header("X-XSRF-TOKEN", token)
			.POST(HttpRequest.BodyPublishers.noBody())
			.build(), HttpResponse.BodyHandlers.ofString());
		assertThat(started.statusCode()).isEqualTo(201);

		Session session = sessions().findSession(cookie(started, "JSESSIONID"));

		assertThat(session.getMaxInactiveInterval()).isEqualTo((int) Duration.ofHours(24).toSeconds());
	}

	@Test
	void 실제_서버에서_로그인한_지_24시간이_지난_Google_세션은_401이고_세션이_사라진다() throws Exception {
		googleUser = users.saveAndFlush(TestData.newUser()).getId();
		Session session = sessions().createSession(null);
		session.getSession()
			.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, new SecurityContextImpl(
					UsernamePasswordAuthenticationToken.authenticated(googleUser.toString(), null, List.of())));
		String cookies = "JSESSIONID=" + session.getId();
		assertThat(session.getMaxInactiveInterval()).isEqualTo((int) Duration.ofHours(12).toSeconds());

		assertThat(send("/me", cookies).statusCode()).isEqualTo(200);
		clock.advance(Duration.ofHours(24));

		assertThat(send("/me", cookies).statusCode()).isEqualTo(401);
		assertThat(sessions().findSession(session.getId())).isNull();
	}

}

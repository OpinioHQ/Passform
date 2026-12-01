package com.opinio.passform.guard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.opinio.passform.repository.UserRepository;
import com.opinio.passform.support.GuardContextTest;
import com.opinio.passform.support.TestData;

import jakarta.servlet.Filter;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

// 요청 앞단 필터를 명시적으로 붙인 MockMvc로 로그인이 필요한 경우를 시험한다. 기존 DB 시험의 MockMvc는 이 필터를 거치지 않는다.
// MockMvc에는 Tomcat의 X-Forwarded-For 해석이 없어, 필터가 그 헤더를 직접 읽지 않는지도 여기서 본다.
// 실제 서버 시험과 같은 GuardContextTest 문맥을 쓴다. 시험마다 다른 주소를 써서 횟수가 섞이지 않는다.
class RequestGuardMockMvcTest extends GuardContextTest {

	private static final AtomicInteger NEXT_ADDRESS = new AtomicInteger(1);

	@Autowired
	private WebApplicationContext context;

	@Autowired
	private ApplicationContext beans;

	@Autowired
	private UserRepository users;

	private MockMvc mockMvc;

	private MockMvc chunkedMockMvc;

	private UUID userId;

	// Content-Length 없이 온(chunked) 요청처럼 길이를 숨긴다. 크기 필터보다 앞에 붙인다.
	private static final Filter HIDE_LENGTH = (request, response, chain) -> chain
		.doFilter(new HttpServletRequestWrapper((HttpServletRequest) request) {

			@Override
			public int getContentLength() {
				return -1;
			}

			@Override
			public long getContentLengthLong() {
				return -1;
			}

			@Override
			public String getHeader(String name) {
				return "content-length".equalsIgnoreCase(name) ? null : super.getHeader(name);
			}

		}, response);

	@BeforeEach
	void setUp() {
		Filter[] guards = guardFilters();
		mockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(guards).apply(springSecurity()).build();
		Filter[] chunked = new Filter[guards.length + 1];
		chunked[0] = HIDE_LENGTH;
		System.arraycopy(guards, 0, chunked, 1, guards.length);
		chunkedMockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(chunked).apply(springSecurity()).build();
		userId = users.saveAndFlush(TestData.newUser()).getId();
	}

	// 등록한 순서 그대로 붙인다.
	private Filter[] guardFilters() {
		return List.of("multipartCsrfHeaderFilter", "submissionRateLimitFilter", "requestSizeFilter",
				"uploadConcurrencyFilterRegistration")
			.stream()
			.map(name -> (Filter) beans.getBean(name, FilterRegistrationBean.class).getFilter())
			.toArray(Filter[]::new);
	}

	private static String nextAddress() {
		int n = NEXT_ADDRESS.getAndIncrement();
		return "192.0." + (n / 250) + "." + (n % 250 + 1);
	}

	private static MockHttpServletRequestBuilder from(MockHttpServletRequestBuilder builder, String address) {
		return builder.with(request -> {
			request.setRemoteAddr(address);
			return request;
		});
	}

	// 화면과 같게 쿠키의 토큰을 X-XSRF-TOKEN 헤더로 보낸다(SecurityConfigTest와 같은 방식).
	private static MockHttpServletRequestBuilder withCsrfHeader(MockHttpServletRequestBuilder builder) {
		String token = UUID.randomUUID().toString();
		return builder.cookie(new Cookie("XSRF-TOKEN", token)).header("X-XSRF-TOKEN", token);
	}

	private MockHttpServletResponse submit(String formId, String address, boolean login, String forwardedFor)
			throws Exception {
		MockHttpServletRequestBuilder request = withCsrfHeader(from(post("/forms/" + formId + "/responses"), address))
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"form_version\":1,\"answers\":[],\"consent_agreed\":true}");
		if (login) {
			request.with(user(userId.toString()));
		}
		if (forwardedFor != null) {
			request.header("X-Forwarded-For", forwardedFor);
		}
		return mockMvc.perform(request).andReturn().getResponse();
	}

	@Test
	void 로그인_제출도_센다() throws Exception {
		String address = nextAddress();
		String formId = UUID.randomUUID().toString();
		for (int i = 0; i < 60; i++) {
			assertThat(submit(formId, address, true, null).getStatus()).isEqualTo(404);
		}

		MockHttpServletResponse limited = submit(formId, address, true, null);

		assertThat(limited.getStatus()).isEqualTo(429);
		assertThat(limited.getContentAsString()).isEqualTo("{\"error\":\"too_many_requests\"}");
		assertThat(limited.getHeader("Retry-After")).isNotNull();
	}

	@Test
	void X_Forwarded_For를_직접_읽지_않고_getRemoteAddr로만_센다() throws Exception {
		String address = nextAddress();
		String formId = UUID.randomUUID().toString();
		for (int i = 0; i < 60; i++) {
			assertThat(submit(formId, address, false, "203.0.113." + (i + 1)).getStatus()).isEqualTo(404);
		}

		assertThat(submit(formId, address, false, "203.0.113.200").getStatus()).isEqualTo(429);
	}

	private MockHttpServletResponse send(MockMvc client, MockHttpServletRequestBuilder request, MediaType type,
			int size) throws Exception {
		byte[] body = new byte[size];
		Arrays.fill(body, (byte) 'x');
		body[0] = '"';
		body[size - 1] = '"';
		return client.perform(withCsrfHeader(request).with(user(userId.toString()))
			.contentType(type)
			.content(body)).andReturn().getResponse();
	}

	@Test
	void 로그인_경로의_2MB를_넘는_본문은_Content_Length가_있든_없든_413_request_too_large다() throws Exception {
		UUID formId = UUID.randomUUID();
		List<RequestCase> cases = List.of(
				new RequestCase("PATCH /forms/{form_id}", () -> patch("/forms/" + formId), MediaType.APPLICATION_JSON),
				new RequestCase("초안 저장", () -> put("/me/forms/" + formId + "/response-draft"), MediaType.APPLICATION_JSON),
				new RequestCase("analyze JSON", () -> post("/forms/" + formId + "/analyze"), MediaType.APPLICATION_JSON),
				new RequestCase("analyze text/plain", () -> post("/forms/" + formId + "/analyze"), MediaType.TEXT_PLAIN));
		for (RequestCase each : cases) {
			for (MockMvc client : List.of(mockMvc, chunkedMockMvc)) {
				String label = each.label() + (client == chunkedMockMvc ? " (chunked)" : "");
				MockHttpServletResponse tooLarge = send(client, each.request().create(), each.type(), 2_000_001);

				assertThat(tooLarge.getStatus()).as(label).isEqualTo(413);
				assertThat(tooLarge.getContentAsString()).as(label).isEqualTo("{\"error\":\"request_too_large\"}");

				MockHttpServletResponse atLimit = send(client, each.request().create(), each.type(), 2_000_000);
				assertThat(atLimit.getStatus()).as(label).isNotEqualTo(413);
				assertThat(atLimit.getContentAsString()).as(label).doesNotContain("request_too_large");
			}
		}
	}

	private interface RequestFactory {

		MockHttpServletRequestBuilder create();

	}

	private record RequestCase(String label, RequestFactory request, MediaType type) {
	}

}

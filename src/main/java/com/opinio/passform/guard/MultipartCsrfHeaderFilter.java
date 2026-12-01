package com.opinio.passform.guard;

import java.io.IOException;

import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// CSRF 헤더 없는 multipart를 본문을 받기 전에 403으로 거부한다(모든 경로).
// 헤더가 없으면 Spring Security가 요청 파라미터에서 토큰을 찾고, 그때 Tomcat이 multipart 본문 전체(최대 501MB)를 디스크에 받는다.
// Spring Security의 CSRF 설정은 그대로다. 화면은 항상 헤더로 보낸다(client.ts csrfHeaders).
public final class MultipartCsrfHeaderFilter extends OncePerRequestFilter {

	static final String HEADER = "X-XSRF-TOKEN";

	private final GuardResponses responses;

	public MultipartCsrfHeaderFilter(GuardResponses responses) {
		this.responses = responses;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		if (GuardPaths.isMultipart(request) && request.getHeader(HEADER) == null) {
			responses.forbid(request, response);
			return;
		}
		chain.doFilter(request, response);
	}

}

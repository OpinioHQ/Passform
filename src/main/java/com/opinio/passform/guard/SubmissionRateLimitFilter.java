package com.opinio.passform.guard;

import java.io.IOException;

import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;

import com.opinio.passform.domain.error.ErrorCode;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// POST /forms/{form_id}/responses(JSON·multipart, 로그인·비로그인 모두)의 횟수를 센다.
// X-XSRF-TOKEN 헤더가 있는 요청만 센다. 다른 사이트의 브라우저는 이 헤더를 붙일 수 없어 방문자의 IP를 대신 막지 못한다.
// 센 요청은 뒤의 판정 결과(201·400·403·409·413·503)와 관계없이 남는다. 429로 거부한 요청은 세지 않는다.
public final class SubmissionRateLimitFilter extends OncePerRequestFilter {

	private final SubmissionRateLimiter limiter;

	private final GuardResponses responses;

	public SubmissionRateLimitFilter(SubmissionRateLimiter limiter, GuardResponses responses) {
		this.limiter = limiter;
		this.responses = responses;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		if (GuardPaths.isSubmission(request) && request.getHeader(MultipartCsrfHeaderFilter.HEADER) != null) {
			// IP는 getRemoteAddr()만 쓴다. X-Forwarded-For는 Tomcat(server.forward-headers-strategy=native)이 해석한다.
			SubmissionRateLimiter.Decision decision = limiter.tryAcquire(request.getRemoteAddr(),
					GuardPaths.formIdOf(request));
			if (!decision.allowed()) {
				response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(decision.retryAfterSeconds()));
				responses.reject(request, response, ErrorCode.TOO_MANY_REQUESTS);
				return;
			}
		}
		chain.doFilter(request, response);
	}

}

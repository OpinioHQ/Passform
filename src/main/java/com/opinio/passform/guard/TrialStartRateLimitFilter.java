package com.opinio.passform.guard;

import java.io.IOException;
import java.util.regex.Pattern;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.web.filter.OncePerRequestFilter;

import com.opinio.passform.domain.error.ErrorCode;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// 로그인 없는 체험 시작(POST /trial, SPEC 4절, AC96)의 횟수를 같은 IP마다 센다. 1분 창과 하루 창을 함께 본다.
// 응답 제출 횟수 제한(SubmissionRateLimitFilter)과 같은 방식이다: 서버 메모리의 고정 창, IP는 getRemoteAddr()만,
// X-XSRF-TOKEN 헤더가 있는 요청만 센다. 429로 거부한 요청은 세지 않는다.
// 1분 창을 먼저 본다. 1분 창이 통과시키고 하루 창이 거부하면 1분 창에만 한 번 더 세지만, 그 IP는 하루 창이 끝날 때까지 어차피 거부된다.
public final class TrialStartRateLimitFilter extends OncePerRequestFilter {

	private static final Pattern START = Pattern.compile("/trial");

	// SubmissionRateLimiter는 (IP, 폼) 칸과 IP 칸을 함께 센다. 체험 시작에는 폼이 없어 고정 값을 넣어 두 칸이 같은 수를 센다.
	private static final String KEY = "trial-start";

	private final SubmissionRateLimiter perMinute;

	private final SubmissionRateLimiter perDay;

	private final GuardResponses responses;

	public TrialStartRateLimitFilter(SubmissionRateLimiter perMinute, SubmissionRateLimiter perDay,
			GuardResponses responses) {
		this.perMinute = perMinute;
		this.perDay = perDay;
		this.responses = responses;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		if (isStart(request) && request.getHeader(MultipartCsrfHeaderFilter.HEADER) != null) {
			SubmissionRateLimiter.Decision decision = perMinute.tryAcquire(request.getRemoteAddr(), KEY);
			if (decision.allowed()) {
				decision = perDay.tryAcquire(request.getRemoteAddr(), KEY);
			}
			if (!decision.allowed()) {
				response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(decision.retryAfterSeconds()));
				responses.reject(request, response, ErrorCode.TOO_MANY_REQUESTS);
				return;
			}
		}
		chain.doFilter(request, response);
	}

	private static boolean isStart(HttpServletRequest request) {
		return HttpMethod.POST.matches(request.getMethod()) && START.matcher(GuardPaths.pathOf(request)).matches();
	}

}

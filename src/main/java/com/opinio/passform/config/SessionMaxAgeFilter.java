package com.opinio.passform.config;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;

import com.opinio.passform.service.CurrentUserService;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

// Google 로그인 세션의 절대 만료(사람 결정, #211). 계속 써도 로그인한 지 max-age가 지나면 다음 요청에서 세션을 끝낸다.
// 로그인 시각은 세션 속성으로 둔다. 로그인 뒤 첫 요청에서 지금 시각(주입한 Clock)을 넣는다. 로그인 성공 처리기는 바꾸지 않는다.
// 끝낸 요청은 그대로 다음 필터로 넘긴다. Spring Security가 세션 없는 비로그인으로 보고, 로그인이 필요한 API는 401이다.
// 체험 세션(TRIAL 권한)은 제외한다. 체험은 다시 로그인할 방법이 없고, 유휴 24시간과 데이터 삭제로 끝난다(SPEC 4절, AC96).
// 세션을 만들지 않는다(getSession(false)만). Tomcat의 세션 생성 시각은 고정 시계로 시험할 수 없어 쓰지 않는다(AGENTS.md 5절).
public final class SessionMaxAgeFilter extends OncePerRequestFilter {

	static final String LOGIN_AT = "passform.loginAt";

	private final Duration maxAge;

	private final Clock clock;

	public SessionMaxAgeFilter(Duration maxAge, Clock clock) {
		this.maxAge = maxAge;
		this.clock = clock;
	}

	Duration maxAge() {
		return maxAge;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		expireIfTooOld(request.getSession(false));
		chain.doFilter(request, response);
	}

	private void expireIfTooOld(HttpSession session) {
		if (session == null) {
			return;
		}
		Authentication authentication = authentication(session);
		if (authentication != null && isTrial(authentication)) {
			return;
		}
		Instant now = clock.instant();
		if (!(session.getAttribute(LOGIN_AT) instanceof Instant loginAt)) {
			if (authentication != null) {
				session.setAttribute(LOGIN_AT, now);
			}
			return;
		}
		if (!now.isBefore(loginAt.plus(maxAge))) {
			session.invalidate();
		}
	}

	private static Authentication authentication(HttpSession session) {
		Object context = session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
		return context instanceof SecurityContext securityContext ? securityContext.getAuthentication() : null;
	}

	private static boolean isTrial(Authentication authentication) {
		return authentication.getAuthorities()
			.stream()
			.anyMatch(authority -> CurrentUserService.TRIAL_AUTHORITY.equals(authority.getAuthority()));
	}

}

package com.opinio.passform.config;

import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

// Google 로그인 세션 유지 시간(사람 결정, #211). 유휴 시간은 server.servlet.session.timeout(기본 12시간)이고,
// 로그인한 뒤 최대 시간은 이 필터가 passform.session.max-age(기본 24시간)로 판정한다. 체험 세션은 TrialController의 24시간 그대로다.
// 순서: 요청 앞단 guard 필터(RequestGuardConfig, HIGHEST_PRECEDENCE+10~+14)보다 뒤, Spring Security 체인(-100)보다 앞.
// Security보다 먼저 세션을 끝내야 같은 요청이 비로그인으로 처리된다.
@Configuration
public class SessionConfig {

	static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 20;

	@Bean
	FilterRegistrationBean<SessionMaxAgeFilter> sessionMaxAgeFilter(
			@Value("${passform.session.max-age}") Duration maxAge, Clock clock) {
		FilterRegistrationBean<SessionMaxAgeFilter> registration = new FilterRegistrationBean<>(
				new SessionMaxAgeFilter(maxAge, clock));
		registration.setOrder(ORDER);
		registration.addUrlPatterns("/*");
		return registration;
	}

}

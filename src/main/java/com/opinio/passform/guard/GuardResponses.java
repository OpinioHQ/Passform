package com.opinio.passform.guard;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;

import com.opinio.passform.domain.error.DomainException;
import com.opinio.passform.domain.error.ErrorCode;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// 필터가 거부한 응답을 만든다. 상태와 {error} 본문은 advice가 정하고, CORS 헤더는 여기서 붙인다.
// 이 응답은 Spring Security의 CORS 필터를 지나지 않는다. 헤더가 없으면 화면(다른 출처)이 응답을 읽지 못해 일반 오류만 보인다.
public final class GuardResponses {

	private final HandlerExceptionResolver resolver;

	private final CorsConfigurationSource cors;

	public GuardResponses(HandlerExceptionResolver resolver, CorsConfigurationSource cors) {
		this.resolver = resolver;
		this.cors = cors;
	}

	void reject(HttpServletRequest request, HttpServletResponse response, ErrorCode code) {
		allowOrigin(request, response);
		ModelAndView handled = resolver.resolveException(request, response, null, new DomainException(code));
		if (handled == null) {
			throw new IllegalStateException("advice가 필터의 거부를 처리하지 못했다: " + code.code());
		}
	}

	// 지금 CSRF 거부와 같은 모양이다(상태 403, 본문 없음. SecurityConfig의 accessDeniedHandler).
	void forbid(HttpServletRequest request, HttpServletResponse response) {
		allowOrigin(request, response);
		response.setStatus(HttpStatus.FORBIDDEN.value());
	}

	// 허용한 출처에서 온 요청에만 붙인다. 판정은 CorsConfigurationSource 빈의 설정 그대로다.
	private void allowOrigin(HttpServletRequest request, HttpServletResponse response) {
		response.addHeader(HttpHeaders.VARY, HttpHeaders.ORIGIN);
		String origin = request.getHeader(HttpHeaders.ORIGIN);
		CorsConfiguration config = cors.getCorsConfiguration(request);
		if (origin == null || config == null) {
			return;
		}
		String allowed = config.checkOrigin(origin);
		if (allowed == null) {
			return;
		}
		response.setHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, allowed);
		if (Boolean.TRUE.equals(config.getAllowCredentials())) {
			response.setHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true");
		}
	}

}

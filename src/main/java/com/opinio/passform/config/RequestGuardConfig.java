package com.opinio.passform.config;

import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.opinio.passform.guard.DataPartLimitInterceptor;
import com.opinio.passform.guard.GuardResponses;
import com.opinio.passform.guard.MultipartCsrfHeaderFilter;
import com.opinio.passform.guard.RequestSizeFilter;
import com.opinio.passform.guard.SubmissionRateLimitFilter;
import com.opinio.passform.guard.SubmissionRateLimiter;
import com.opinio.passform.guard.TrialStartRateLimitFilter;
import com.opinio.passform.guard.UploadConcurrencyFilter;

// 요청 앞단의 남용 방지 필터(보안 감사 H-1·H-2). Spring Security 체인 밖에서, 그보다 먼저 돈다.
// 폼 본문 필터(FormContentFilter, -9900)도 본문을 읽으므로 그보다 앞에 둔다. 문자 인코딩 필터(가장 앞)만 먼저 돈다.
// 순서: CSRF 헤더 없는 multipart 거부 → 제출 횟수 → 체험 시작 횟수 → 본문 크기 → 동시 업로드. 횟수는 크기 판정(413)보다 먼저 센다.
@Configuration
public class RequestGuardConfig {

	private static final int FIRST = Ordered.HIGHEST_PRECEDENCE + 10;

	// CORS 설정은 SecurityConfig의 빈이다. Spring MVC의 mvcHandlerMappingIntrospector도 같은 타입이라 이름으로 고른다.
	@Bean
	GuardResponses guardResponses(@Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver,
			@Qualifier("corsConfigurationSource") CorsConfigurationSource cors) {
		return new GuardResponses(resolver, cors);
	}

	@Bean
	SubmissionRateLimiter submissionRateLimiter(@Value("${passform.submission-rate.per-form}") int perForm,
			@Value("${passform.submission-rate.per-address}") int perAddress,
			@Value("${passform.submission-rate.window}") Duration window,
			@Value("${passform.submission-rate.max-cells}") int maxCells, Clock clock) {
		return new SubmissionRateLimiter(new SubmissionRateLimiter.Settings(perForm, perAddress, window, maxCells), clock);
	}

	// 로그인 없는 체험 시작(SPEC 4절, AC96): 같은 IP마다 1분에 PER_MINUTE회, 하루(24시간 창)에 PER_DAY회.
	@Bean
	TrialStartRateLimitFilter trialStartRateLimitFilter(@Value("${passform.guest-trial.start-per-minute}") int perMinute,
			@Value("${passform.guest-trial.start-per-day}") int perDay,
			@Value("${passform.submission-rate.max-cells}") int maxCells, Clock clock, GuardResponses responses) {
		return new TrialStartRateLimitFilter(
				new SubmissionRateLimiter(new SubmissionRateLimiter.Settings(perMinute, perMinute, Duration.ofMinutes(1),
						maxCells), clock),
				new SubmissionRateLimiter(new SubmissionRateLimiter.Settings(perDay, perDay, Duration.ofDays(1), maxCells),
						clock),
				responses);
	}

	@Bean
	UploadConcurrencyFilter uploadConcurrencyFilter(@Value("${passform.upload.max-in-flight-bytes}") long maxInFlightBytes,
			GuardResponses responses) {
		return new UploadConcurrencyFilter(maxInFlightBytes, responses);
	}

	@Bean
	FilterRegistrationBean<MultipartCsrfHeaderFilter> multipartCsrfHeaderFilter(GuardResponses responses) {
		return registration(new MultipartCsrfHeaderFilter(responses), FIRST);
	}

	@Bean
	FilterRegistrationBean<SubmissionRateLimitFilter> submissionRateLimitFilter(SubmissionRateLimiter limiter,
			GuardResponses responses) {
		return registration(new SubmissionRateLimitFilter(limiter, responses), FIRST + 1);
	}

	@Bean
	FilterRegistrationBean<TrialStartRateLimitFilter> trialStartRateLimitFilterRegistration(
			TrialStartRateLimitFilter filter) {
		return registration(filter, FIRST + 2);
	}

	@Bean
	FilterRegistrationBean<RequestSizeFilter> requestSizeFilter(GuardResponses responses) {
		return registration(new RequestSizeFilter(responses), FIRST + 3);
	}

	@Bean
	FilterRegistrationBean<UploadConcurrencyFilter> uploadConcurrencyFilterRegistration(UploadConcurrencyFilter filter) {
		return registration(filter, FIRST + 4);
	}

	// data 부분 크기는 Tomcat이 multipart를 나눈 뒤에만 알 수 있어 필터가 아니라 컨트롤러 직전에서 본다.
	@Bean
	WebMvcConfigurer dataPartLimit() {
		return new WebMvcConfigurer() {

			@Override
			public void addInterceptors(InterceptorRegistry registry) {
				registry.addInterceptor(new DataPartLimitInterceptor());
			}

		};
	}

	private static <T extends jakarta.servlet.Filter> FilterRegistrationBean<T> registration(T filter, int order) {
		FilterRegistrationBean<T> registration = new FilterRegistrationBean<>(filter);
		registration.setOrder(order);
		registration.addUrlPatterns("/*");
		return registration;
	}

}

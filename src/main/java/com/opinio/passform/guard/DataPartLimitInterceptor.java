package com.opinio.passform.guard;

import org.springframework.web.servlet.HandlerInterceptor;

import com.opinio.passform.domain.error.DomainException;
import com.opinio.passform.domain.error.ErrorCode;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;

// 응답 제출·수정 multipart의 data 부분(답 JSON)은 2,000,000바이트까지다. 넘으면 413 request_too_large.
// 요청 전체(100MB)는 필터가 본문을 읽기 전에 막았다. data 부분의 크기는 Tomcat이 multipart를 나눈 뒤에야 알 수 있으므로,
// 로그인 확인이 끝나고 JSON으로 읽기 전인 이 자리에서 본다.
public final class DataPartLimitInterceptor implements HandlerInterceptor {

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
		if (GuardPaths.isMultipart(request) && GuardPaths.isResponseUpload(request)) {
			Part data = request.getPart("data");
			if (data != null && data.getSize() > RequestSizeFilter.BODY_BYTES) {
				throw new DomainException(ErrorCode.REQUEST_TOO_LARGE);
			}
		}
		return true;
	}

}

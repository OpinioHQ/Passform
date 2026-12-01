package com.opinio.passform.guard;

import java.io.IOException;

import org.springframework.web.filter.OncePerRequestFilter;

import com.opinio.passform.domain.error.ErrorCode;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// 요청 본문 크기 한도(보안 감사 H-2). 한도는 Content-Type이 아니라 경로로 나눈다.
// - 응답 제출·수정 multipart: 요청 전체 100,000,000바이트. 넘거나 Content-Length가 없으면 413 file_too_large
// - 제작자 첨부 업로드: 바꾸지 않는다(계정 500MB만 적용)
// - 그 밖의 모든 경로·모든 Content-Type: 2,000,000바이트. 넘으면 413 request_too_large
// Content-Length로 판정할 수 있으면 본문을 읽기 전에 거부하고, 없으면(chunked) 한도를 넘는 순간 읽기를 끊는다.
public final class RequestSizeFilter extends OncePerRequestFilter {

	public static final long RESPONSE_UPLOAD_BYTES = 100_000_000L;

	public static final long BODY_BYTES = 2_000_000L;

	private final GuardResponses responses;

	public RequestSizeFilter(GuardResponses responses) {
		this.responses = responses;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		if (GuardPaths.isCreatorAttachment(request)) {
			chain.doFilter(request, response);
			return;
		}
		long length = request.getContentLengthLong();
		boolean multipart = GuardPaths.isMultipart(request);
		if (multipart && GuardPaths.isResponseUpload(request)) {
			// Tomcat은 multipart 본문을 자기 입력 버퍼에서 직접 읽어 감쌀 수 없다. 길이를 모르면 받지 않는다.
			// 브라우저의 FormData 전송에는 항상 Content-Length가 있다.
			if (length < 0 || length > RESPONSE_UPLOAD_BYTES) {
				responses.reject(request, response, ErrorCode.FILE_TOO_LARGE);
				return;
			}
			chain.doFilter(request, response);
			return;
		}
		// 다른 경로의 multipart도 같은 이유로 길이를 모르면 받지 않는다.
		if (length > BODY_BYTES || (multipart && length < 0)) {
			responses.reject(request, response, ErrorCode.REQUEST_TOO_LARGE);
			return;
		}
		try {
			chain.doFilter(new LimitedBodyRequest(request, BODY_BYTES), response);
		}
		catch (IOException | ServletException | RuntimeException exception) {
			// advice를 거치지 않는 곳(예: 폼 본문 필터)에서 끊긴 경우다. advice 안에서 끊기면 advice가 413으로 낸다.
			if (!bodyCut(exception) || response.isCommitted()) {
				throw exception;
			}
			response.reset();
			responses.reject(request, response, ErrorCode.REQUEST_TOO_LARGE);
		}
	}

	private static boolean bodyCut(Throwable exception) {
		for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
			if (cause instanceof BodyTooLargeException) {
				return true;
			}
		}
		return false;
	}

}

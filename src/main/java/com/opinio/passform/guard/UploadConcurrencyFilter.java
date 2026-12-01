package com.opinio.passform.guard;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.web.filter.OncePerRequestFilter;

import com.opinio.passform.domain.error.ErrorCode;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// 서버 전체가 동시에 받는 응답 업로드의 상한(보안 감사 H-2). 운영 디스크(EBS 30GB)를 OS·이미지·DB·백업·로그와 함께 쓴다.
// 응답 제출·수정 multipart의 Content-Length 합계가 상한을 넘게 되는 새 요청은 본문을 읽기 전에 503 storage_unavailable로 거부한다.
// 요청이 성공·실패·중단 어느 쪽으로 끝나도 합계에서 뺀다. 길이는 앞선 크기 필터가 확인했다.
public final class UploadConcurrencyFilter extends OncePerRequestFilter {

	private final long maxInFlightBytes;

	private final AtomicLong inFlightBytes = new AtomicLong();

	private final GuardResponses responses;

	public UploadConcurrencyFilter(long maxInFlightBytes, GuardResponses responses) {
		this.maxInFlightBytes = maxInFlightBytes;
		this.responses = responses;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		long length = request.getContentLengthLong();
		if (length <= 0 || !GuardPaths.isMultipart(request) || !GuardPaths.isResponseUpload(request)) {
			chain.doFilter(request, response);
			return;
		}
		if (!reserve(length)) {
			responses.reject(request, response, ErrorCode.STORAGE_UNAVAILABLE);
			return;
		}
		try {
			chain.doFilter(request, response);
		}
		finally {
			inFlightBytes.addAndGet(-length);
		}
	}

	// 지금 받는 중인 요청들의 Content-Length 합계. 시험이 해제를 확인하는 데 쓴다.
	public long inFlightBytes() {
		return inFlightBytes.get();
	}

	private boolean reserve(long length) {
		while (true) {
			long current = inFlightBytes.get();
			if (current + length > maxInFlightBytes) {
				return false;
			}
			if (inFlightBytes.compareAndSet(current, current + length)) {
				return true;
			}
		}
	}

}

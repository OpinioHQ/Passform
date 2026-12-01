package com.opinio.passform.guard;

import java.io.IOException;

// 크기 한도를 넘은 본문을 읽는 순간 낸다. 읽던 쪽이 감싸도 advice가 원인을 보고 413 request_too_large로 바꾼다.
public class BodyTooLargeException extends IOException {

	private static final long serialVersionUID = 1L;

	public BodyTooLargeException(long limitBytes) {
		super("요청 본문이 " + limitBytes + "바이트를 넘었다");
	}

}

package com.opinio.passform.guard;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

// Content-Length 없이(chunked) 온 본문도 한도를 넘는 순간 읽기를 끊는다. 넘은 뒤의 바이트는 읽지 않는다.
final class LimitedBodyRequest extends HttpServletRequestWrapper {

	private final long limitBytes;

	private ServletInputStream limited;

	LimitedBodyRequest(HttpServletRequest request, long limitBytes) {
		super(request);
		this.limitBytes = limitBytes;
	}

	@Override
	public ServletInputStream getInputStream() throws IOException {
		if (limited == null) {
			limited = new LimitedStream(super.getInputStream(), limitBytes);
		}
		return limited;
	}

	@Override
	public BufferedReader getReader() throws IOException {
		String encoding = getCharacterEncoding();
		Charset charset = encoding == null ? StandardCharsets.UTF_8 : Charset.forName(encoding);
		return new BufferedReader(new InputStreamReader(getInputStream(), charset));
	}

	private static final class LimitedStream extends ServletInputStream {

		private final ServletInputStream source;

		private final long limitBytes;

		private long read;

		LimitedStream(ServletInputStream source, long limitBytes) {
			this.source = source;
			this.limitBytes = limitBytes;
		}

		@Override
		public int read() throws IOException {
			requireWithinLimit();
			int value = source.read();
			if (value >= 0) {
				read++;
				requireWithinLimit();
			}
			return value;
		}

		// 한도 바로 다음 1바이트까지만 읽어 넘었는지 판단한다.
		@Override
		public int read(byte[] buffer, int offset, int length) throws IOException {
			requireWithinLimit();
			if (length == 0) {
				return 0;
			}
			int count = source.read(buffer, offset, (int) Math.min(length, limitBytes + 1 - read));
			if (count > 0) {
				read += count;
				requireWithinLimit();
			}
			return count;
		}

		private void requireWithinLimit() throws BodyTooLargeException {
			if (read > limitBytes) {
				throw new BodyTooLargeException(limitBytes);
			}
		}

		@Override
		public boolean isFinished() {
			return source.isFinished();
		}

		@Override
		public boolean isReady() {
			return source.isReady();
		}

		@Override
		public void setReadListener(ReadListener listener) {
			source.setReadListener(listener);
		}

	}

}

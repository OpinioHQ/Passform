package com.opinio.passform.support;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

// 실제 서버에 HTTP/1.1을 소켓으로 직접 보낸다. HttpClient는 서버가 본문을 다 받기 전에 응답하고 끊으면 응답 대신 예외를 낸다.
// 본문을 보내지 않고 머리만 보낸 요청에 응답이 오면, 서버가 본문을 읽기 전에 판정했다는 뜻이다(읽으려 했다면 기다리다 시간 초과).
public final class RawHttp {

	public static final int TIMEOUT_MILLIS = 5_000;

	private RawHttp() {
	}

	public record Reply(int status, Map<String, List<String>> headers, String body) {

		public String header(String name) {
			List<String> values = headers.get(name.toLowerCase(Locale.ROOT));
			return values == null ? null : String.join(", ", values);
		}

	}

	// declaredLength가 null이면 chunked로 보낸다. body가 null이면 머리만 보내고 응답을 기다린다.
	public static Reply send(int port, String method, String path, Map<String, String> headers, Long declaredLength,
			byte[] body) throws IOException {
		try (Socket socket = new Socket("localhost", port)) {
			socket.setSoTimeout(TIMEOUT_MILLIS);
			OutputStream out = socket.getOutputStream();
			StringBuilder head = new StringBuilder(method + " " + path + " HTTP/1.1\r\nHost: localhost:" + port + "\r\n");
			headers.forEach((name, value) -> head.append(name).append(": ").append(value).append("\r\n"));
			head.append(declaredLength == null ? "Transfer-Encoding: chunked\r\n" : "Content-Length: " + declaredLength + "\r\n");
			head.append("Connection: close\r\n\r\n");
			out.write(head.toString().getBytes(StandardCharsets.ISO_8859_1));
			out.flush();
			// 서버가 한도에서 끊으면 쓰기가 실패할 수 있다. 응답을 읽는 것이 목적이라 쓰기 실패는 무시한다.
			CompletableFuture<Void> writing = body == null ? CompletableFuture.completedFuture(null)
					: CompletableFuture.runAsync(() -> write(out, body, declaredLength == null));
			Reply reply = read(socket.getInputStream());
			writing.cancel(true);
			return reply;
		}
	}

	private static void write(OutputStream out, byte[] body, boolean chunked) {
		try {
			int step = 64 * 1024;
			for (int offset = 0; offset < body.length; offset += step) {
				int length = Math.min(step, body.length - offset);
				if (chunked) {
					out.write((Integer.toHexString(length) + "\r\n").getBytes(StandardCharsets.ISO_8859_1));
				}
				out.write(body, offset, length);
				if (chunked) {
					out.write("\r\n".getBytes(StandardCharsets.ISO_8859_1));
				}
			}
			if (chunked) {
				out.write("0\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
			}
			out.flush();
		}
		catch (IOException ignored) {
			// 서버가 먼저 응답하고 연결을 닫았다.
		}
	}

	private static Reply read(InputStream in) throws IOException {
		ByteArrayOutputStream headBytes = new ByteArrayOutputStream();
		int matched = 0;
		while (matched < 4) {
			int next = in.read();
			if (next < 0) {
				throw new IOException("응답 머리 전에 연결이 끊겼다");
			}
			headBytes.write(next);
			matched = (next == (matched % 2 == 0 ? '\r' : '\n')) ? matched + 1 : (next == '\r' ? 1 : 0);
		}
		String[] lines = headBytes.toString(StandardCharsets.ISO_8859_1).split("\r\n");
		int status = Integer.parseInt(lines[0].split(" ")[1]);
		Map<String, List<String>> headers = new LinkedHashMap<>();
		for (int i = 1; i < lines.length; i++) {
			int colon = lines[i].indexOf(':');
			if (colon > 0) {
				headers.computeIfAbsent(lines[i].substring(0, colon).trim().toLowerCase(Locale.ROOT), key -> new ArrayList<>())
					.add(lines[i].substring(colon + 1).trim());
			}
		}
		return new Reply(status, headers, readBody(in, headers));
	}

	private static String readBody(InputStream in, Map<String, List<String>> headers) throws IOException {
		ByteArrayOutputStream body = new ByteArrayOutputStream();
		List<String> encoding = headers.get("transfer-encoding");
		if (encoding != null && encoding.contains("chunked")) {
			while (true) {
				String size = line(in);
				int length = Integer.parseInt(size.split(";")[0].trim(), 16);
				if (length == 0) {
					return body.toString(StandardCharsets.UTF_8);
				}
				body.write(in.readNBytes(length));
				line(in);
			}
		}
		List<String> length = headers.get("content-length");
		if (length != null) {
			body.write(in.readNBytes(Integer.parseInt(length.get(0))));
			return body.toString(StandardCharsets.UTF_8);
		}
		return "";
	}

	private static String line(InputStream in) throws IOException {
		ByteArrayOutputStream line = new ByteArrayOutputStream();
		int previous = -1;
		while (true) {
			int next = in.read();
			if (next < 0) {
				return line.toString(StandardCharsets.ISO_8859_1);
			}
			if (previous == '\r' && next == '\n') {
				byte[] bytes = line.toByteArray();
				return new String(bytes, 0, bytes.length - 1, StandardCharsets.ISO_8859_1);
			}
			line.write(next);
			previous = next;
		}
	}

}

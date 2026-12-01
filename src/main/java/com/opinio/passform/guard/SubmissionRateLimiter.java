package com.opinio.passform.guard;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

// 응답 제출 횟수 제한(보안 감사 H-1 부분 완화). 같은 IP·같은 폼과 같은 IP 전체(모든 폼 합계)를 고정 창으로 센다.
// 서버 메모리에만 둔다. 서버가 한 대라는 전제다(ARCHITECTURE 10절). 재시작하면 기록이 사라진다.
// 칸마다 (창 시작 시각, 건수)만 저장한다. 시각은 주입한 Clock으로만 잰다(AGENTS.md 5절).
public final class SubmissionRateLimiter {

	public record Settings(int perForm, int perAddress, Duration window, int maxCells) {

		public Settings {
			if (perForm < 1 || perAddress < 1 || maxCells < 2 || window.isNegative() || window.isZero()) {
				throw new IllegalArgumentException("횟수 제한 설정이 잘못되었다: " + this);
			}
		}

	}

	// 거부하면 retryAfterSeconds는 넘은 칸의 창이 끝날 때까지 남은 초(올림, 1 이상)다.
	public record Decision(boolean allowed, long retryAfterSeconds) {

		static final Decision ALLOWED = new Decision(true, 0);

	}

	private record Window(long startMillis, int count) {
	}

	private final Settings settings;

	private final Clock clock;

	private final Map<String, Window> cells = new HashMap<>();

	// 창이 지난 칸은 칸 수가 상한에 닿을 때 지운다. 이 시각 전에는 다시 훑지 않는다.
	private long nextPurgeMillis = Long.MIN_VALUE;

	public SubmissionRateLimiter(Settings settings, Clock clock) {
		this.settings = settings;
		this.clock = clock;
	}

	// 두 칸 중 하나라도 상한에 닿았으면 세지 않고 거부한다. 통과하면 두 칸을 함께 1씩 늘린다.
	// 칸 수 상한이 찼으면 기록이 없는 새 칸은 만들지 않는다. 그 칸 때문에 거부하지 않는다.
	public synchronized Decision tryAcquire(String remoteAddr, String formId) {
		long now = clock.millis();
		long windowMillis = settings.window().toMillis();
		String address = keyOf("ip|" + ClientAddress.keyOf(remoteAddr));
		String pair = keyOf("form|" + ClientAddress.keyOf(remoteAddr) + "|" + formId);

		Window addressWindow = current(address, now, windowMillis);
		Window pairWindow = current(pair, now, windowMillis);
		long retryAfter = 0;
		if (addressWindow != null && addressWindow.count() >= settings.perAddress()) {
			retryAfter = Math.max(retryAfter, secondsLeft(addressWindow, now, windowMillis));
		}
		if (pairWindow != null && pairWindow.count() >= settings.perForm()) {
			retryAfter = Math.max(retryAfter, secondsLeft(pairWindow, now, windowMillis));
		}
		if (retryAfter > 0) {
			return new Decision(false, retryAfter);
		}
		count(address, addressWindow, now);
		count(pair, pairWindow, now);
		return Decision.ALLOWED;
	}

	// 칸 키는 경로의 form_id 문자열을 그대로 담되 SHA-256으로 줄인 고정 길이 값이다(44자).
	// 요청 줄은 8KB까지 들어오므로, 원문을 키로 두면 긴 form_id로 칸 100,000개가 수백 MB가 되어 힙(768MB)을 다 쓸 수 있다.
	static String keyOf(String raw) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
			return Base64.getEncoder().encodeToString(digest);
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256은 모든 JVM에 있다", e);
		}
	}

	// 시험이 칸 수 상한을 확인하는 데 쓴다.
	public synchronized int cellCount() {
		return cells.size();
	}

	// 창이 지난 칸은 없는 것으로 본다.
	private Window current(String key, long now, long windowMillis) {
		Window window = cells.get(key);
		if (window == null || now - window.startMillis() >= windowMillis) {
			return null;
		}
		return window;
	}

	private void count(String key, Window window, long now) {
		if (window != null) {
			cells.put(key, new Window(window.startMillis(), window.count() + 1));
			return;
		}
		if (!cells.containsKey(key) && cells.size() >= settings.maxCells()) {
			purgeExpired(now);
			if (cells.size() >= settings.maxCells()) {
				return;
			}
		}
		cells.put(key, new Window(now, 1));
	}

	private void purgeExpired(long now) {
		if (now < nextPurgeMillis) {
			return;
		}
		long windowMillis = settings.window().toMillis();
		long earliestEnd = Long.MAX_VALUE;
		for (Iterator<Window> it = cells.values().iterator(); it.hasNext();) {
			Window window = it.next();
			long end = window.startMillis() + windowMillis;
			if (now >= end) {
				it.remove();
			}
			else {
				earliestEnd = Math.min(earliestEnd, end);
			}
		}
		// 꽉 찬 동안 칸이 하나씩 끝날 때마다 전체를 훑지 않도록 1초에 한 번까지만 지운다.
		nextPurgeMillis = earliestEnd == Long.MAX_VALUE ? now : Math.max(earliestEnd, now + 1000);
	}

	private static long secondsLeft(Window window, long now, long windowMillis) {
		long left = window.startMillis() + windowMillis - now;
		return Math.max(1, (left + 999) / 1000);
	}

}

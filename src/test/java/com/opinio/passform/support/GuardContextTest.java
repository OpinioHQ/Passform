package com.opinio.passform.support;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.TestPropertySource;

// 요청 앞단 필터(보안 감사 H-1·H-2)와 글자 수 기본 상한 시험이 함께 쓰는 문맥. 이 클래스를 상속한 시험은 문맥 하나를 공유한다.
// Caddy 뒤와 같게 server.forward-headers-strategy=native로 띄우고, 동시 업로드 상한은 시험용으로 60,000,000바이트로 낮춘다.
// 기본 문맥과 나누므로 횟수·동시 업로드 기록이 다른 시험 클래스로 새지 않는다. 문맥이 하나 늘어 DB 연결 수를 줄여 둔다.
// 이 문맥의 시험은 MockMvc csrf()를 쓰지 않는다. csrf()는 문맥의 CSRF 저장소를 바꿔 실제 서버 시험이 토큰 쿠키를 못 받게 한다.
@Import({ MemoryFileStorage.Config.class, GuardContextTest.Clocks.class })
@TestPropertySource(properties = { "server.forward-headers-strategy=native",
		"passform.upload.max-in-flight-bytes=" + GuardContextTest.IN_FLIGHT_CAP,
		"spring.datasource.hikari.maximum-pool-size=4" })
public abstract class GuardContextTest extends DatabaseTest {

	public static final long IN_FLIGHT_CAP = 60_000_000L;

	@TestConfiguration(proxyBeanMethods = false)
	public static class Clocks {

		@Bean
		@Primary
		MovableClock movableClock() {
			return new MovableClock();
		}

	}

	// 시험이 앞으로 돌릴 수 있는 시계(AGENTS.md 5절, 주입한 Clock).
	public static final class MovableClock extends Clock {

		private volatile Instant now = TestData.NOW;

		public void advance(Duration duration) {
			now = now.plus(duration);
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return now;
		}

	}

}

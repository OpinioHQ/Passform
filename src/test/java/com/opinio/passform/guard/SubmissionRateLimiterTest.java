package com.opinio.passform.guard;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import com.opinio.passform.guard.SubmissionRateLimiter.Decision;
import com.opinio.passform.guard.SubmissionRateLimiter.Settings;

// 제출 횟수 기록기의 판정(보안 감사 H-1 부분 완화). 시간은 앞으로 돌릴 수 있는 시험용 시계로 잰다.
class SubmissionRateLimiterTest {

	private static final Settings DEFAULT = new Settings(60, 300, Duration.ofMinutes(1), 100_000);

	private static final class MovableClock extends Clock {

		private Instant now = Instant.parse("2026-11-05T00:00:00Z");

		void advance(Duration duration) {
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

	private final MovableClock clock = new MovableClock();

	@Test
	void 같은_IP와_폼은_60건까지_받고_61번째는_창이_끝날_때까지_남은_초와_함께_거부한다() {
		SubmissionRateLimiter limiter = new SubmissionRateLimiter(DEFAULT, clock);
		for (int i = 0; i < 60; i++) {
			assertThat(limiter.tryAcquire("10.0.0.1", "f1").allowed()).isTrue();
			clock.advance(Duration.ofMillis(100));
		}

		Decision limited = limiter.tryAcquire("10.0.0.1", "f1");

		assertThat(limited.allowed()).isFalse();
		// 창은 첫 요청 시각에 시작했고 6초가 지났다.
		assertThat(limited.retryAfterSeconds()).isEqualTo(54);
		assertThat(limiter.tryAcquire("10.0.0.2", "f1").allowed()).isTrue();
		assertThat(limiter.tryAcquire("10.0.0.1", "f2").allowed()).isTrue();
	}

	@Test
	void 창이_끝나면_같은_IP도_다시_받는다() {
		SubmissionRateLimiter limiter = new SubmissionRateLimiter(DEFAULT, clock);
		for (int i = 0; i < 60; i++) {
			limiter.tryAcquire("10.0.0.1", "f1");
		}
		clock.advance(Duration.ofSeconds(59));
		assertThat(limiter.tryAcquire("10.0.0.1", "f1").allowed()).isFalse();

		clock.advance(Duration.ofSeconds(1));

		assertThat(limiter.tryAcquire("10.0.0.1", "f1").allowed()).isTrue();
	}

	@Test
	void 같은_IP는_모든_폼_합계_300건까지만_받는다() {
		SubmissionRateLimiter limiter = new SubmissionRateLimiter(DEFAULT, clock);
		for (int form = 0; form < 6; form++) {
			for (int i = 0; i < 50; i++) {
				assertThat(limiter.tryAcquire("10.0.0.1", "f" + form).allowed()).isTrue();
			}
		}

		assertThat(limiter.tryAcquire("10.0.0.1", "f6").allowed()).isFalse();
		assertThat(limiter.tryAcquire("10.0.0.2", "f6").allowed()).isTrue();
	}

	@Test
	void 거부한_요청은_IP_전체_건수에도_세지_않는다() {
		SubmissionRateLimiter limiter = new SubmissionRateLimiter(DEFAULT, clock);
		for (int i = 0; i < 60; i++) {
			limiter.tryAcquire("10.0.0.1", "f1");
		}
		for (int i = 0; i < 240; i++) {
			assertThat(limiter.tryAcquire("10.0.0.1", "f1").allowed()).isFalse();
		}

		for (int i = 0; i < 60; i++) {
			assertThat(limiter.tryAcquire("10.0.0.1", "f2").allowed()).as("%d번째", i + 1).isTrue();
		}
	}

	@Test
	void 긴_form_id도_문자열_그대로_구분해_세고_칸_키는_고정_길이다() {
		SubmissionRateLimiter limiter = new SubmissionRateLimiter(new Settings(1, 300, Duration.ofMinutes(1), 100), clock);
		String longForm = "f".repeat(8_000);

		assertThat(limiter.tryAcquire("10.0.0.1", longForm).allowed()).isTrue();
		assertThat(limiter.tryAcquire("10.0.0.1", longForm).allowed()).isFalse();
		assertThat(limiter.tryAcquire("10.0.0.1", longForm + "g").allowed()).isTrue();
		assertThat(SubmissionRateLimiter.keyOf("form|10.0.0.1|" + longForm)).hasSize(44);
	}

	@Test
	void IPv6는_앞_64비트가_같으면_한_IP다() {
		SubmissionRateLimiter limiter = new SubmissionRateLimiter(new Settings(2, 300, Duration.ofMinutes(1), 100), clock);
		assertThat(limiter.tryAcquire("2001:db8:1:2::1", "f1").allowed()).isTrue();
		assertThat(limiter.tryAcquire("2001:db8:1:2:aaaa:bbbb:cccc:dddd", "f1").allowed()).isTrue();

		assertThat(limiter.tryAcquire("2001:0db8:0001:0002::ffff", "f1").allowed()).isFalse();
		assertThat(limiter.tryAcquire("2001:db8:1:3::1", "f1").allowed()).isTrue();
		// IPv4 대응 IPv6 주소는 IPv4 주소로 센다.
		assertThat(ClientAddress.keyOf("::ffff:10.0.0.1")).isEqualTo(ClientAddress.keyOf("10.0.0.1"));
	}

	@Test
	void 칸_수_상한이_찬_동안_새_칸은_기록하지_않고_통과시키고_창이_지난_칸을_지운_뒤에는_다시_센다() {
		SubmissionRateLimiter limiter = new SubmissionRateLimiter(new Settings(1, 300, Duration.ofMinutes(1), 4), clock);
		limiter.tryAcquire("10.0.0.1", "f1");
		limiter.tryAcquire("10.0.0.2", "f1");
		assertThat(limiter.cellCount()).isEqualTo(4);

		for (int i = 0; i < 5; i++) {
			assertThat(limiter.tryAcquire("10.0.0.3", "f1").allowed()).isTrue();
		}
		assertThat(limiter.cellCount()).isEqualTo(4);
		// 이미 있는 칸은 계속 센다.
		assertThat(limiter.tryAcquire("10.0.0.1", "f1").allowed()).isFalse();

		clock.advance(Duration.ofMinutes(1));
		assertThat(limiter.tryAcquire("10.0.0.3", "f1").allowed()).isTrue();
		assertThat(limiter.tryAcquire("10.0.0.3", "f1").allowed()).isFalse();
		assertThat(limiter.cellCount()).isLessThanOrEqualTo(4);
	}

}

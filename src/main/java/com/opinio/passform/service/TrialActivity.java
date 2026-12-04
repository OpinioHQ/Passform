package com.opinio.passform.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.opinio.passform.domain.user.User;
import com.opinio.passform.repository.UserRepository;

// 체험 사용자의 마지막 요청 시각(SPEC 4절, AC96). 요청마다 쓰지 않고 사용자마다 WRITE_INTERVAL에 한 번만 DB에 쓴다.
// 그래서 저장된 값은 실제 마지막 요청보다 최대 WRITE_INTERVAL만큼 이르다. 삭제는 그만큼 일찍 일어날 수 있다.
// 마지막으로 쓴 시각은 서버 메모리에만 둔다(서버 한 대 전제, ARCHITECTURE 10절). 재시작하면 첫 요청에서 다시 쓴다.
@Service
public class TrialActivity {

	static final Duration WRITE_INTERVAL = Duration.ofMinutes(5);

	private final UserRepository users;

	private final Clock clock;

	private final Map<UUID, Instant> lastWritten = new ConcurrentHashMap<>();

	public TrialActivity(UserRepository users, Clock clock) {
		this.users = users;
		this.clock = clock;
	}

	@Transactional
	public void touch(UUID userId) {
		Instant now = clock.instant();
		Instant written = lastWritten.get(userId);
		if (written != null && now.isBefore(written.plus(WRITE_INTERVAL))) {
			return;
		}
		lastWritten.put(userId, now);
		users.touchLastActive(userId, User.GUEST_PROVIDER, now);
	}

	// 지운 사용자의 기록을 메모리에서도 뺀다.
	void forget(UUID userId) {
		lastWritten.remove(userId);
	}

}

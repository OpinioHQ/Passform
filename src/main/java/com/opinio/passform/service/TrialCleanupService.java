package com.opinio.passform.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.opinio.passform.domain.user.User;
import com.opinio.passform.repository.UserRepository;

// 체험 데이터 삭제(SPEC 4절, AC96). 마지막 요청 뒤 RETENTION이 지난 체험 사용자와 그 데이터를 모두 지운다.
// 스케줄러가 부르며 트랜잭션을 두지 않는다: 사용자 한 명씩 TrialPurger의 자기 트랜잭션으로 지운다.
// 같은 시점에 여러 번 돌아도 지운 사용자는 다시 찾지 않고, 동시에 같은 사람을 잡으면 행 잠금 뒤 한쪽만 지운다.
// 시스템 스위치(passform.guest-trial.enabled)가 꺼져 있어도 돈다. 이미 만든 체험 데이터도 24시간 뒤 지워야 하기 때문이다.
@Service
public class TrialCleanupService {

	private static final Logger log = LoggerFactory.getLogger(TrialCleanupService.class);

	static final Duration RETENTION = Duration.ofHours(24);

	private final UserRepository users;

	private final TrialPurger purger;

	private final Clock clock;

	private TrialActivity activity;

	public TrialCleanupService(UserRepository users, TrialPurger purger, Clock clock) {
		this.users = users;
		this.purger = purger;
		this.clock = clock;
	}

	@Autowired(required = false)
	public void setActivity(TrialActivity activity) {
		this.activity = activity;
	}

	// 한 번 실행하고 지운 체험 사용자 수를 돌려준다. 한 사람에서 실패해도 나머지는 계속 지운다.
	public int run() {
		Instant cutoff = clock.instant().minus(RETENTION);
		int deleted = 0;
		for (UUID userId : users.findIdsByProviderInactiveSince(User.GUEST_PROVIDER, cutoff)) {
			try {
				if (purger.purge(userId, cutoff)) {
					deleted++;
					if (activity != null) {
						activity.forget(userId);
					}
				}
			}
			catch (RuntimeException e) {
				// 다음 주기에 다시 지운다. 예외 메시지에 값이 섞일 수 있어 종류만 남긴다.
				log.warn("trial_cleanup_failed user_id={} cause={}", userId, e.getClass().getSimpleName());
			}
		}
		return deleted;
	}

}

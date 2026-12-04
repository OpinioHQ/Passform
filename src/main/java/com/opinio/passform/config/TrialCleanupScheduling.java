package com.opinio.passform.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import com.opinio.passform.service.TrialCleanupService;

// 체험 데이터 삭제 스케줄러(SPEC 4절, AC96). 주기는 설정값이다(기본 10분). 체험 스위치와 관계없이 돈다.
// test 프로필에서는 돌지 않는다. 테스트는 고정 시계로 TrialCleanupService.run()을 직접 부른다.
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@Profile("!test")
public class TrialCleanupScheduling {

	private static final Logger log = LoggerFactory.getLogger(TrialCleanupScheduling.class);

	private final TrialCleanupService cleanup;

	public TrialCleanupScheduling(TrialCleanupService cleanup) {
		this.cleanup = cleanup;
	}

	@Scheduled(fixedDelayString = "${passform.guest-trial.cleanup-interval:PT10M}",
			initialDelayString = "${passform.guest-trial.cleanup-initial-delay:PT2M}")
	void purge() {
		try {
			int deleted = cleanup.run();
			if (deleted > 0) {
				log.info("trial_cleanup deleted={}", deleted);
			}
		}
		catch (RuntimeException e) {
			// 다음 주기에 다시 돈다. 예외 메시지에 값이 섞일 수 있어 종류만 남긴다.
			log.warn("trial_cleanup_failed cause={}", e.getClass().getSimpleName());
		}
	}

}

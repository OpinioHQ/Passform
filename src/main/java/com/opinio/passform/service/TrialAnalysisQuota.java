package com.opinio.passform.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.opinio.passform.service.analysis.AnalysisQuota;

// 체험 사용자의 AI 결과 탐색 하루 한도(SPEC 4절, AC96). 사용자당 perUser회, 체험 사용자 전체 합계 total회다.
// 값은 설정(passform.guest-trial.analysis-per-user-per-day·analysis-total-per-day, 기본 10·200)으로 받는다. 운영에서 바꿀 수 있게 하려고다.
// 날짜는 Asia/Seoul 기준이고 날짜가 바뀌면 모두 0부터 센다. 시각은 주입한 Clock으로만 읽는다(AGENTS 5절).
// 서버 메모리에만 센다(서버 한 대 전제, ARCHITECTURE 10절). 재시작하면 그날 기록이 사라진다.
// 받아들인 요청은 결과(되묻기·오류 포함)와 관계없이 센다. Google 사용자는 세지 않는다.
@Service
public class TrialAnalysisQuota implements AnalysisQuota {

	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	private final TrialRules trialRules;

	private final Clock clock;

	private final int perUser;

	private final int total;

	private final Map<UUID, Integer> usedByUser = new HashMap<>();

	private LocalDate day;

	private int usedTotal;

	public TrialAnalysisQuota(TrialRules trialRules, Clock clock,
			@Value("${passform.guest-trial.analysis-per-user-per-day:10}") int perUser,
			@Value("${passform.guest-trial.analysis-total-per-day:200}") int total) {
		this.trialRules = trialRules;
		this.clock = clock;
		this.perUser = perUser;
		this.total = total;
	}

	@Override
	public void acquire(UUID userId) {
		if (!trialRules.isTrialUser(userId)) {
			return;
		}
		count(userId);
	}

	private synchronized void count(UUID userId) {
		LocalDate today = clock.instant().atZone(SEOUL).toLocalDate();
		if (!today.equals(day)) {
			day = today;
			usedTotal = 0;
			usedByUser.clear();
		}
		int used = usedByUser.getOrDefault(userId, 0);
		if (used >= perUser || usedTotal >= total) {
			throw TrialRules.limitReached("analysis");
		}
		usedByUser.put(userId, used + 1);
		usedTotal++;
	}

}

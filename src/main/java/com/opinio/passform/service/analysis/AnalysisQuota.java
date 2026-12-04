package com.opinio.passform.service.analysis;

import java.util.UUID;

// AI 결과 탐색의 하루 사용 한도(SPEC 4절, AC96). 넘으면 LLM을 부르기 전에 예외로 거절한다.
// 지금은 체험 사용자에게만 걸린다. 주입되지 않는 시험 문맥에서는 NONE이고 한도가 없다.
public interface AnalysisQuota {

	AnalysisQuota NONE = userId -> {
	};

	void acquire(UUID userId);

}

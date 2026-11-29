package com.opinio.passform.service.analysis;

import java.time.Instant;
import java.util.UUID;

import com.opinio.passform.domain.error.ErrorCode;

import tools.jackson.databind.node.ObjectNode;

// 분석 요청 추적 기록(trace)을 받는 쪽(ARCHITECTURE 8절). 운영 구현은 설정으로 켜고 JSON Lines 파일에 한 줄씩 쓴다.
// 저장소 없이 판정만 시험하는 테스트와 골든 실행기에서는 주입되지 않아 NONE이다.
public interface AnalysisTracer {

	AnalysisTracer NONE = new AnalysisTracer() {

		@Override
		public boolean enabled() {
			return false;
		}

		@Override
		public Instant now() {
			return Instant.EPOCH;
		}

		@Override
		public void write(TraceRecord record) {
		}

	};

	// 꺼져 있으면 분석 경로가 기록을 만들지 않는다.
	boolean enabled();

	// 기록의 ts. 주입한 Clock의 현재 시각이다(AGENTS 5절).
	Instant now();

	// 실패해도 예외를 밖으로 내지 않는다. 분석 응답은 기록과 무관하다.
	void write(TraceRecord record);

	// body는 user·versions·error 칸을 null로 둔 기록이다. 받는 쪽이 사용자 가명 키, 버전 정보, 오류 코드를 채운다.
	// userId는 가명 키를 만드는 데만 쓰고 기록에 넣지 않는다. error는 오류로 끝난 요청의 코드이고 아니면 null이다.
	record TraceRecord(UUID userId, ObjectNode body, ErrorCode error) {
	}

}

package com.opinio.passform.service;

import java.util.Map;
import java.util.UUID;

import com.opinio.passform.domain.error.DomainException;
import com.opinio.passform.domain.error.ErrorCode;
import com.opinio.passform.domain.form.Form;

// 공모전 기간 한정 로그인 없는 체험의 한도와 연결 규칙(SPEC 4절, AC96).
// 체험 사용자와 체험 폼(체험 사용자가 만든 폼)이 아니면 아무것도 바꾸지 않는다.
// 저장소 없이 판정만 시험하는 문맥에서는 주입되지 않아 NONE이고, 그때는 지금 동작 그대로다.
public interface TrialRules {

	TrialRules NONE = new TrialRules() {
	};

	// 체험 사용자 한 명이 만들 수 있는 폼 수(예시 폼·복사 포함, 지운 폼도 센다).
	int FORM_LIMIT = 3;

	// 체험 폼 하나가 받을 수 있는 제출 응답 수(예시 응답 포함).
	int RESPONSE_LIMIT = 30;

	default boolean isTrialUser(UUID userId) {
		return false;
	}

	// 폼 만들기·복사 전에 부른다.
	default void requireFormSlot(UUID ownerId) {
	}

	// 파일을 올리기 전에 부른다(제작자 첨부와 응답 파일).
	default void requireNoUploads(UUID userId) {
	}

	// 체험 사용자의 폼 정의에는 응답자 파일 첨부를 켤 수 없다.
	default void requireNoResponseFiles(UUID ownerId, Map<String, Object> definition) {
	}

	// 배포 때 공유 링크를 만드는지. 체험 사용자의 폼은 만들지 않는다(QR도 없다).
	default boolean sharesLink(UUID ownerId) {
		return true;
	}

	// 공개 조회·제출·초안·내 폼함에서 이 폼이 보이는지. 체험 폼은 그 체험 사용자 본인에게만 보인다.
	// viewerId는 로그인 사용자 ID이고 비로그인이면 null이다.
	default boolean visibleTo(Form form, UUID viewerId) {
		return true;
	}

	// 응답·초안·내 폼함에 연결할 사용자. 체험 사용자가 체험 폼이 아닌 폼에 응답하면 비로그인처럼 null이다.
	default UUID linkedUser(Form form, UUID userId) {
		return userId;
	}

	// 내 폼함 저장·계정 초안 전에 부른다. 체험 사용자는 체험 폼이 아닌 폼을 넣을 수 없다.
	default void requireSavable(Form form, UUID userId) {
	}

	// 체험 폼의 제출 응답 상한. 제출을 저장하기 전에 폼 행을 잠근 상태로 부른다.
	default void requireResponseSlot(Form form) {
	}

	static DomainException limitReached(String reason) {
		return new DomainException(ErrorCode.TRIAL_LIMIT_REACHED, Map.of("reason", reason));
	}

}

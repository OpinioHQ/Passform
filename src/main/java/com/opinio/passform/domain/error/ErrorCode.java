package com.opinio.passform.domain.error;

import java.util.Locale;

// API 오류 코드. HTTP 상태는 여기 두지 않고 advice(ApiExceptionHandler.statusOf)에서만 정한다.
// 코드를 더할 때: 이 enum, statusOf의 switch, ApiExceptionHandlerTest의 EXPECTED 표에 한 줄씩 더한다.
public enum ErrorCode {

	NOT_FOUND, FORBIDDEN, INVALID_REQUEST, INTERNAL_ERROR,
	SCHEMA_INVALID, INVALID_PAYMENT_LINK, INVALID_BRANCH, INVALID_DISPLAY_MODE, CONSENT_TEMPLATE_REQUIRED,
	AI_SUMMARY_LOCKED, INVALID_TRANSITION, RESPONSE_LIMIT_REACHED, FORM_CLOSED,
	CONSENT_REQUIRED, REQUIRED_MISSING, INVALID_INPUT_FORMAT_VALUE, INVALID_OPTION, CHARACTER_LIMIT_EXCEEDED,
	FORM_VERSION_CHANGED, UNSUPPORTED_KEY,
	// 제출 후 수정·취소(SPEC 5절 205~206행).
	HISTORY_ONLY, NOT_EDITABLE, NOT_CANCELLABLE,
	// 분석 API(SPEC 5절 246행).
	INVALID_CONTEXT, LLM_UNAVAILABLE,
	// 첨부와 저장 공간(SPEC 5절 131~134행, 199행, 209행). storage_unavailable은 사람 결정(#63)이다.
	INVALID_FILE_TYPE, FILE_TOO_LARGE, STORAGE_QUOTA_EXCEEDED, ATTACHMENT_REMOVED, STORAGE_UNAVAILABLE,
	// 제작자가 파일 첨부를 켜지 않은 문항에 보낸 응답 파일.
	FILE_UPLOAD_NOT_ALLOWED,
	// QR은 공유 링크가 생긴 뒤에만 만든다(SPEC 5절 136행).
	NOT_OPEN,
	// 테스트 기간 한정 사용 경험 평가(SPEC 4절 61행, AC95).
	INVALID_EXPERIENCE, ALREADY_RATED, SURVEY_CLOSED,
	// 응답 제출 횟수 제한과 요청 본문 크기 한도(보안 감사 H-1·H-2). 요청 앞단의 필터가 낸다.
	TOO_MANY_REQUESTS, REQUEST_TOO_LARGE,
	// 공모전 기간 한정 로그인 없는 체험(SPEC 4절, AC96). 어떤 한도인지는 details의 reason이 알린다.
	TRIAL_LIMIT_REACHED;

	// 응답의 error 값이다(예: not_found).
	public String code() {
		return name().toLowerCase(Locale.ROOT);
	}

}

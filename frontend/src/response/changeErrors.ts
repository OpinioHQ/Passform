/** 제출 후 수정·취소의 오류 안내(T10 #61, SPEC 5절 205~206행). */
import { ApiError } from '../api/client';
import { trialLimitMessage } from '../trial/trialLimit';

/** 제출 전 화면 검사와 서버의 `file_too_large`가 함께 쓰는 문구(문항별 25MB, 한 번에 보내는 파일 100MB). */
export const FILE_TOO_LARGE_TEXT =
  '한 문항의 파일 합계는 25MB까지, 한 번에 보내는 파일은 모두 합쳐 100MB까지예요.';

/**
 * 응답 파일과 요청 한도 오류 안내. 답과 파일은 화면에 그대로 있다.
 * `too_many_requests`·`request_too_large`는 서버 앞단의 제출 횟수·요청 크기 한도다(보안 감사 H-1·H-2).
 */
const FILE_ERRORS: Record<string, string> = {
  invalid_file_type: '이미지, PDF, ZIP, PPT, DOC, HWP 파일만 첨부할 수 있어요.',
  file_too_large: FILE_TOO_LARGE_TEXT,
  too_many_requests: '제출이 잠시 몰렸어요. 1분 뒤 다시 제출해 주세요.',
  request_too_large: '보내는 내용이 너무 커요. 내용을 줄여 다시 시도해 주세요.',
  file_upload_not_allowed:
    '파일 첨부를 허용하지 않은 문항이 있어요. 새로고침한 뒤 다시 시도해 주세요.',
  storage_quota_exceeded:
    '폼을 만든 사람의 저장 공간이 부족해 저장하지 못했어요. 폼을 보낸 사람에게 알려 주세요.',
  storage_unavailable:
    '파일 저장소에 연결하지 못했어요. 쓴 답과 파일은 그대로 있으니 잠시 후 다시 시도해 주세요.',
};

export function fileErrorText(code: string): string | null {
  return FILE_ERRORS[code] ?? null;
}

export function changeErrorText(e: unknown): string {
  const trialLimit = trialLimitMessage(e);
  if (trialLimit) return trialLimit;
  if (e instanceof ApiError) {
    const code = (e.detail as { error?: unknown } | null)?.error;
    if (code === 'form_closed') return '폼이 마감되어 수정하거나 취소할 수 없어요.';
    if (code === 'history_only') return '폼이나 받은 응답이 삭제되어 조회만 할 수 있어요.';
    if (code === 'not_editable') return '제작자가 응답 수정을 허용하지 않아요.';
    if (code === 'not_cancellable') return '제작자가 응답 취소를 허용하지 않아요.';
    if (typeof code === 'string' && fileErrorText(code)) return fileErrorText(code) as string;
    if (e.status === 404) return '이 제출 내역을 찾을 수 없어요.';
    if (e.status === 401) return '로그인이 필요해요. 다시 로그인해 주세요.';
  }
  return '처리하지 못했어요. 잠시 후 다시 시도해 주세요.';
}

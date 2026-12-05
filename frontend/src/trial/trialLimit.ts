import { ApiError } from '../api/client';

/**
 * 체험 한도(`409 trial_limit_reached`, SPEC 4절, AC96)의 `reason`별 안내. 다시 해도 안 되는 한도라 화면은 "다시 시도"를 두지 않는다.
 * 분석은 체험 사용자당 한도와 체험 사용자 전체 한도에서 서버가 같은 `reason`을 주므로 나누지 않는다.
 */
const BY_REASON: Record<string, string> = {
  forms: '체험에서는 폼을 3개까지 만들 수 있어요. 지운 폼도 개수에 들어가요.',
  responses: '체험 폼은 응답을 30건까지 받을 수 있어요.',
  analysis: '오늘 체험에서 쓸 수 있는 AI 분석 횟수를 다 썼어요.',
  saved_form: '체험 중에는 다른 폼을 내 폼함에 담을 수 없어요.',
  uploads: '체험에서는 파일을 올릴 수 없어요.',
};

/** 체험 한도에 걸린 오류면 그 문구, 아니면 `null`. 오류 코드 원문은 보이지 않는다. */
export function trialLimitMessage(error: unknown): string | null {
  if (!(error instanceof ApiError) || typeof error.detail !== 'object' || error.detail === null) {
    return null;
  }
  const { error: code, reason } = error.detail as { error?: unknown; reason?: unknown };
  if (code !== 'trial_limit_reached' || typeof reason !== 'string') return null;
  return Object.prototype.hasOwnProperty.call(BY_REASON, reason) ? BY_REASON[reason] : null;
}

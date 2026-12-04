import type { ProfileKey } from './form';
import type { ResponseAnswer } from './response';

/** `GET /me` (`docs/SPEC.md` 5절) */
export interface MeResponse {
  user_id: string;
  name: string;
  email: string;
  deadline_reminder: boolean;
}

/** `GET /trial`(SPEC 4절 공모전 기간 한정 체험, AC96). `enabled`는 시스템 스위치, `active`는 지금 세션이 체험 세션인지다. */
export interface TrialStatus {
  enabled: boolean;
  active: boolean;
}

/** `POST /trial`의 결과. 서버가 미리 만든 예시 폼이다. */
export interface TrialStarted {
  form_id: string;
}

/** `PATCH /me/settings`의 입력(SPEC 109행). 빠진 값은 서버가 유지한다. */
export interface SettingsInput {
  deadline_reminder?: boolean;
}

/** `GET /me/notifications`의 항목(SPEC 212행). 순서는 서버가 정한다(created_at 내림차순 → id 오름차순). */
export interface NotificationView {
  notification_id: string;
  form_id: string;
  type: 'deadline';
  created_at: string;
  read: boolean;
}

/** `GET /me/storage` (SPEC 108행) */
export interface StorageUsage {
  used_bytes: number;
  limit_bytes: number;
}

export type PersonalInfo = Partial<Record<ProfileKey, string>>;

/** `GET /me/profiles`의 항목(SPEC 111행). */
export interface Profile {
  profile_id: string;
  label: string;
  personal_info: PersonalInfo;
}

/** `POST /me/profiles`, `PUT /me/profiles/{profile_id}`의 입력(SPEC 112행). */
export interface ProfileInput {
  label: string;
  personal_info: PersonalInfo;
}

export interface CreatedProfile {
  profile_id: string;
}

/** `POST /forms/{form_id}/autofill`의 출력(SPEC 114행). 저장·제출하지 않는 제안이다. */
export interface AutofillResult {
  answers: ResponseAnswer[];
  unfilled: string[];
}

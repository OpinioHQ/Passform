import React from 'react';
import type { MeResponse } from '../types/api';

/**
 * 공모전 기간 한정 로그인 없는 체험(SPEC 4절, AC96).
 * 서버는 체험 사용자의 계정 메일을 예약 도메인(`.invalid`, 실제로 쓸 수 없는 주소) 아래에 만든다(`User.guest`).
 * `GET /me`에 필드를 더하지 않고 이 주소로 체험 계정을 알아본다. 그래서 체험 여부를 알려고 API를 더 부르지 않는다.
 */
const TRIAL_EMAIL_DOMAIN = '@passform.invalid';

export function isTrialAccount(me: Pick<MeResponse, 'email'> | null | undefined): boolean {
  return typeof me?.email === 'string' && me.email.endsWith(TRIAL_EMAIL_DOMAIN);
}

// 머리 줄이 `GET /me`를 받으면 알려 준다. 다른 화면은 이 값을 읽기만 한다(추가 호출 없음).
let current = false;
const listeners = new Set<() => void>();

export function setTrialAccount(next: boolean) {
  if (current === next) return;
  current = next;
  listeners.forEach((listener) => listener());
}

function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

/** 지금 브라우저가 체험 계정이면 true. 머리 줄이 로그인 상태를 받기 전에는 false다. */
export function useTrialAccount(): boolean {
  return React.useSyncExternalStore(
    subscribe,
    () => current,
    () => false,
  );
}

// 체험을 시작하면 체험 안내를 "닫기"를 누를 때까지 띄운다. 시작은 전체 페이지 이동이고 새로고침해도 남아야 해서
// 탭 저장소에 둔다. 닫기와 체험 끝내기(로그아웃) 때 지운다.
const NOTICE_KEY = 'passform.trial-notice';

export function markTrialNotice() {
  try {
    window.sessionStorage.setItem(NOTICE_KEY, '1');
  } catch {
    // 저장소를 못 쓰면 안내 없이 시작한다.
  }
}

/** 띄울 안내가 있는지. 읽기만 한다(지우는 것은 clearTrialNotice). */
export function hasTrialNotice(): boolean {
  try {
    return window.sessionStorage.getItem(NOTICE_KEY) === '1';
  } catch {
    return false;
  }
}

export function clearTrialNotice() {
  try {
    window.sessionStorage.removeItem(NOTICE_KEY);
  } catch {
    // 저장소를 못 쓰면 지울 것도 없다.
  }
}

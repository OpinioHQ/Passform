/**
 * 제출 내역·내가 만든 폼 목록의 검색과 "더 보기"(사람 결정, 2026-11-29).
 * 검색은 화면에 보이는 제목으로 한다. 빈 제목 폼도 "제목 없는 폼"으로 찾는다.
 */
import React from 'react';

/** 처음 보이는 개수이자 "더 보기" 한 번에 늘리는 개수. */
export const PAGE_SIZE = 10;

/** 보이는 제목에 검색어가 들어 있는가. 대소문자와 검색어 앞뒤 공백은 무시한다. */
export function titleMatches(shownTitle: string, query: string): boolean {
  const q = query.trim().toLowerCase();
  return q === '' || shownTitle.toLowerCase().includes(q);
}

/**
 * 지금 보일 개수. 꼭 보여야 하는 항목(`keepIndex`, 없으면 -1)이 `limit` 밖이면 그 항목까지 늘린다.
 */
export function shownCount(limit: number, total: number, keepIndex = -1): number {
  return Math.min(total, Math.max(limit, keepIndex + 1));
}

/**
 * "더 보기"로 늘린 한도. `resetKey`(정렬·검색어)가 바뀌면 다시 `PAGE_SIZE`부터다.
 * `more(shown)`은 지금 보이는 개수에서 `PAGE_SIZE`만큼 늘린다.
 */
export function useShowMore(resetKey: string): [number, (shown: number) => void] {
  const [state, setState] = React.useState({ key: resetKey, limit: PAGE_SIZE });
  const limit = state.key === resetKey ? state.limit : PAGE_SIZE;
  const more = React.useCallback(
    (shown: number) => setState({ key: resetKey, limit: shown + PAGE_SIZE }),
    [resetKey],
  );
  return [limit, more];
}

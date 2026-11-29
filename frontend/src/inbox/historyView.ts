/**
 * 제출 내역 목록의 정렬과 검색(AGENTS.md 5절 "제출 이력"). 서버는 최근 제출순 목록을 주고, 나머지는 화면이 계산한다.
 */
import { displayTitle } from '../formTitle';
import type { ResponseHistoryItem } from '../types/api';
import { titleMatches } from './listTools';

export type HistoryOrder = 'recent' | 'oldest' | 'title';

export const historyOrders: ReadonlyArray<readonly [HistoryOrder, string]> = [
  ['recent', '최근 제출순'],
  ['oldest', '오래된 제출순'],
  ['title', '제목순'],
];

/** 서버의 UUID 순서(소문자 16진 문자열 순)와 같다. */
function byResponseId(a: ResponseHistoryItem, b: ResponseHistoryItem): number {
  return a.response_id < b.response_id ? -1 : a.response_id > b.response_id ? 1 : 0;
}

const submittedTime = (item: ResponseHistoryItem) => Date.parse(item.submitted_at);
const titleCollator = new Intl.Collator('ko');

/**
 * 최근 제출순: 서버 순서 그대로(`submitted_at` 내림차순 → `response_id` 오름차순). 주소가 없을 때 고르는
 * 첫 항목(서버 순서 첫 항목)이 목록 맨 위에 오도록 다시 정렬하지 않는다.
 * 오래된 제출순: `submitted_at` 오름차순 → `response_id` 오름차순.
 * 제목순: 보이는 제목 가나다순 → `submitted_at` 내림차순 → `response_id` 오름차순.
 */
export function sortHistory(
  items: ResponseHistoryItem[],
  order: HistoryOrder,
): ResponseHistoryItem[] {
  if (order === 'recent') return [...items];
  const compare = (a: ResponseHistoryItem, b: ResponseHistoryItem): number => {
    switch (order) {
      case 'oldest':
        return submittedTime(a) - submittedTime(b);
      case 'title':
        return (
          titleCollator.compare(displayTitle(a.form_title), displayTitle(b.form_title)) ||
          submittedTime(b) - submittedTime(a)
        );
    }
  };
  return [...items].sort((a, b) => compare(a, b) || byResponseId(a, b));
}

/** 검색어에 맞는 항목만 남기고 정렬한다. */
export function viewHistory(
  items: ResponseHistoryItem[],
  order: HistoryOrder,
  query: string,
): ResponseHistoryItem[] {
  return sortHistory(
    items.filter((item) => titleMatches(displayTitle(item.form_title), query)),
    order,
  );
}

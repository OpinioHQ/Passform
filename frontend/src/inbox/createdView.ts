/**
 * 내가 만든 폼 목록의 정렬과 검색(AGENTS.md 5절 "내가 만든 폼"). 목록에 생성 시각이 없어서
 * 서버가 준 순서(생성 시각 내림차순 → `form_id` 오름차순)를 생성순으로 쓴다.
 */
import { statusLabel } from '../builder/messages';
import { displayTitle } from '../formTitle';
import type { CreatorFormSummary } from '../types/api';
import { titleMatches } from './listTools';

export type CreatedOrder = 'recent' | 'title' | 'deadline_soon' | 'responses';

export const createdOrders: ReadonlyArray<readonly [CreatedOrder, string]> = [
  ['recent', '최근 생성순'],
  ['title', '제목순'],
  ['deadline_soon', '마감 임박순'],
  ['responses', '응답 많은 순'],
];

/** 카드에 보이는 제목과 같다. */
export const createdTitle = (form: CreatorFormSummary) => displayTitle(form.title.trim());

const titleCollator = new Intl.Collator('ko');

/** 마감 임박순에서 앞에 오는 폼(카드 배지가 "배포 중"이고 마감이 있는 폼)의 마감 시각. 아니면 `null`. */
function openDeadline(form: CreatorFormSummary, now: number): number | null {
  if (form.deadline === null || statusLabel(form.status, form.deadline, now) !== '배포 중') {
    return null;
  }
  return Date.parse(form.deadline);
}

/**
 * 최근 생성순: 서버 순서.
 * 제목순: 보이는 제목 가나다순 → 서버 순서.
 * 마감 임박순: 배포 중이고 마감이 안 지난 폼의 `deadline` 오름차순 → 나머지(마감 없음·초안·마감)는 서버 순서.
 * 응답 많은 순: `response_count` 내림차순 → 서버 순서.
 */
export function sortCreated(
  forms: CreatorFormSummary[],
  order: CreatedOrder,
  now: number,
): CreatorFormSummary[] {
  const compare = (a: CreatorFormSummary, b: CreatorFormSummary): number => {
    switch (order) {
      case 'recent':
        return 0;
      case 'title':
        return titleCollator.compare(createdTitle(a), createdTitle(b));
      case 'deadline_soon': {
        const x = openDeadline(a, now);
        const y = openDeadline(b, now);
        if (x === null || y === null) return x === y ? 0 : x === null ? 1 : -1;
        return x - y;
      }
      case 'responses':
        return b.response_count - a.response_count;
    }
  };
  return forms
    .map((form, index) => ({ form, index }))
    .sort((a, b) => compare(a.form, b.form) || a.index - b.index)
    .map(({ form }) => form);
}

/** 검색어에 맞는 폼만 남기고 정렬한다. */
export function viewCreated(
  forms: CreatorFormSummary[],
  order: CreatedOrder,
  query: string,
  now: number,
): CreatorFormSummary[] {
  return sortCreated(
    forms.filter((form) => titleMatches(createdTitle(form), query)),
    order,
    now,
  );
}

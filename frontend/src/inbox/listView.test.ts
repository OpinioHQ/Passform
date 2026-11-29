import { describe, expect, it } from 'vitest';
import type { CreatorFormSummary, ResponseHistoryItem } from '../types/api';
import { sortCreated, viewCreated } from './createdView';
import { sortHistory, viewHistory, type HistoryOrder } from './historyView';
import { shownCount, titleMatches } from './listTools';

function item(id: string, patch: Partial<ResponseHistoryItem> = {}): ResponseHistoryItem {
  return {
    response_id: id,
    form_id: `form-${id}`,
    form_title: id,
    form_version: 1,
    submitted_at: '2026-11-01T00:00:00Z',
    updated_at: null,
    editable: false,
    cancellable: false,
    ...patch,
  };
}

function created(id: string, patch: Partial<CreatorFormSummary> = {}): CreatorFormSummary {
  return {
    form_id: id,
    title: id,
    status: 'open',
    deadline: null,
    share_url: null,
    response_count: 0,
    ...patch,
  };
}

const responseIds = (items: ResponseHistoryItem[]) => items.map((x) => x.response_id);
const formIds = (forms: CreatorFormSummary[]) => forms.map((f) => f.form_id);
const NOW = Date.parse('2026-11-29T00:00:00Z');

describe('검색 (보이는 제목)', () => {
  it('대소문자와 검색어 앞뒤 공백을 무시한다', () => {
    expect(titleMatches('Passform 설문', '  passFORM ')).toBe(true);
    expect(titleMatches('Passform 설문', 'pass form')).toBe(false);
  });

  it('빈 검색어는 모두 남긴다', () => {
    expect(titleMatches('아무 제목', '   ')).toBe(true);
  });

  it('빈 제목 폼은 "제목 없는 폼"으로 찾는다', () => {
    const items = [item('r1', { form_title: '  ' }), item('r2', { form_title: '동아리 신청' })];
    expect(responseIds(viewHistory(items, 'recent', '제목 없'))).toEqual(['r1']);
    const forms = [created('f1', { title: '' }), created('f2', { title: '동아리 신청' })];
    expect(formIds(viewCreated(forms, 'recent', '제목 없는', NOW))).toEqual(['f1']);
    expect(formIds(viewCreated(forms, 'recent', ' 동아리 ', NOW))).toEqual(['f2']);
  });
});

describe('제출 내역 정렬 (AGENTS.md 5절 제출 이력)', () => {
  const items = [
    item('b2', { form_title: '하늘', submitted_at: '2026-11-02T00:00:00Z' }),
    item('a1', { form_title: '가을', submitted_at: '2026-11-03T00:00:00Z' }),
    item('c3', { form_title: '가을', submitted_at: '2026-11-01T00:00:00Z' }),
    item('a0', { form_title: '하늘', submitted_at: '2026-11-02T00:00:00Z' }),
  ];

  it('최근 제출순은 서버 순서(submitted_at 내림차순 → response_id 오름차순) 그대로다', () => {
    const server = [...items].sort(
      (a, b) =>
        Date.parse(b.submitted_at) - Date.parse(a.submitted_at) ||
        (a.response_id < b.response_id ? -1 : 1),
    );
    expect(responseIds(server)).toEqual(['a1', 'a0', 'b2', 'c3']);
    expect(responseIds(sortHistory(server, 'recent'))).toEqual(['a1', 'a0', 'b2', 'c3']);
    expect(responseIds(sortHistory(items, 'recent'))).toEqual(responseIds(items));
  });

  it('오래된 제출순: submitted_at 오름차순 → response_id 오름차순', () => {
    expect(responseIds(sortHistory(items, 'oldest'))).toEqual(['c3', 'a0', 'b2', 'a1']);
  });

  it('제목순: 보이는 제목 가나다순 → submitted_at 내림차순 → response_id 오름차순', () => {
    expect(responseIds(sortHistory(items, 'title'))).toEqual(['a1', 'c3', 'a0', 'b2']);
  });

  it('제목순에서 빈 제목은 "제목 없는 폼"으로 놓인다', () => {
    const titled = [
      item('r1', { form_title: '하늘' }),
      item('r2', { form_title: '' }),
      item('r3', { form_title: '가을' }),
    ];
    expect(responseIds(sortHistory(titled, 'title'))).toEqual(['r3', 'r2', 'r1']);
  });

  it.each(['oldest', 'title'] as HistoryOrder[])(
    '%s 에서 값이 모두 같으면 response_id 오름차순이다',
    (order) => {
      const tied = [item('c9'), item('0a'), item('b1')].map((x) => ({ ...x, form_title: '같음' }));
      expect(responseIds(sortHistory(tied, order))).toEqual(['0a', 'b1', 'c9']);
    },
  );
});

describe('내가 만든 폼 정렬 (AGENTS.md 5절 내가 만든 폼)', () => {
  // 서버 순서(생성 시각 내림차순 → form_id 오름차순)로 받은 목록이다.
  const server = [
    created('n1', { title: '하늘', response_count: 3 }),
    created('n2', { title: '가을', deadline: '2026-12-10T00:00:00Z', response_count: 5 }),
    created('n3', { title: '', status: 'draft', deadline: '2026-12-01T00:00:00Z' }),
    created('n4', { title: '나무', deadline: '2026-11-20T00:00:00Z', response_count: 3 }),
    created('n5', { title: '가을', deadline: '2026-12-05T00:00:00Z', response_count: 5 }),
    created('n6', { title: '다리', status: 'closed', deadline: '2026-12-02T00:00:00Z' }),
    created('n7', { title: '라면', deadline: '2026-12-05T00:00:00Z' }),
  ];

  it('최근 생성순은 서버 순서 그대로다', () => {
    expect(formIds(sortCreated(server, 'recent', NOW))).toEqual([
      'n1',
      'n2',
      'n3',
      'n4',
      'n5',
      'n6',
      'n7',
    ]);
  });

  it('제목순: 보이는 제목 가나다순 → 서버 순서', () => {
    expect(formIds(sortCreated(server, 'title', NOW))).toEqual([
      'n2',
      'n5',
      'n4',
      'n6',
      'n7',
      'n3',
      'n1',
    ]);
  });

  it('마감 임박순: 배포 중이고 마감이 안 지난 폼의 deadline 오름차순 → 나머지(마감 없음·초안·마감)는 서버 순서', () => {
    // n4는 마감이 지나 배지가 "마감"이다. n3은 초안, n6은 마감, n1은 마감 없음.
    expect(formIds(sortCreated(server, 'deadline_soon', NOW))).toEqual([
      'n5',
      'n7',
      'n2',
      'n1',
      'n3',
      'n4',
      'n6',
    ]);
  });

  it('응답 많은 순: response_count 내림차순 → 서버 순서', () => {
    expect(formIds(sortCreated(server, 'responses', NOW))).toEqual([
      'n2',
      'n5',
      'n1',
      'n4',
      'n3',
      'n6',
      'n7',
    ]);
  });
});

describe('보이는 개수', () => {
  it('한도 안에서 전체보다 많이 보이지 않는다', () => {
    expect(shownCount(10, 25)).toBe(10);
    expect(shownCount(30, 25)).toBe(25);
  });

  it('꼭 보여야 하는 항목이 한도 밖이면 그 항목까지 늘린다', () => {
    expect(shownCount(10, 25, 14)).toBe(15);
    expect(shownCount(10, 25, 3)).toBe(10);
    expect(shownCount(10, 25, -1)).toBe(10);
  });
});

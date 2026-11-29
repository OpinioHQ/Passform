// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { CreatorFormSummary, ResponseHistoryItem } from '../types/api';
import { CreatedPage } from './CreatedPage';
import { HistoryPage } from './HistoryPage';

afterEach(cleanup);

const pad = (n: number) => String(n).padStart(2, '0');

/** 1번이 가장 최근 제출이다. */
function historyItems(total: number): ResponseHistoryItem[] {
  return Array.from({ length: total }, (_, i) => ({
    response_id: `r${pad(i + 1)}`,
    form_id: `f${pad(i + 1)}`,
    form_title: `폼 ${pad(i + 1)}`,
    form_version: 1,
    submitted_at: new Date(Date.UTC(2026, 10, 28, 0, 0) - i * 60_000).toISOString(),
    updated_at: null,
    editable: false,
    cancellable: false,
  }));
}

function createdForms(total: number): CreatorFormSummary[] {
  return Array.from({ length: total }, (_, i) => ({
    form_id: `f${pad(i + 1)}`,
    title: `폼 ${pad(i + 1)}`,
    status: 'draft',
    deadline: null,
    share_url: null,
    response_count: i,
  }));
}

function renderHistory(items: ResponseHistoryItem[], selectedId?: string) {
  return render(
    <MemoryRouter>
      <HistoryPage
        items={items}
        problem={null}
        selectedId={selectedId}
        detail={{ status: 'idle' }}
        onSelect={vi.fn()}
        onNavigate={vi.fn()}
        onEdit={vi.fn()}
        onCancel={vi.fn(() => Promise.resolve())}
      />
    </MemoryRouter>,
  );
}

const historyTitles = () =>
  Array.from(document.querySelectorAll('.history-choice strong')).map((el) => el.textContent);
const createdTitles = () =>
  Array.from(document.querySelectorAll('.creator-card:not(.dashed-card) h2')).map(
    (el) => el.textContent,
  );
const moreButton = () => screen.queryByRole('button', { name: '더 보기' });

describe('제출 내역 더 보기', () => {
  it('11개 이상이면 10개만 보이고, 누르면 10개씩 늘며 남은 게 없으면 버튼이 사라진다', () => {
    renderHistory(historyItems(25));
    expect(historyTitles()).toHaveLength(10);
    fireEvent.click(moreButton()!);
    expect(historyTitles()).toHaveLength(20);
    fireEvent.click(moreButton()!);
    expect(historyTitles()).toHaveLength(25);
    expect(moreButton()).toBeNull();
  });

  it('10개 이하면 버튼이 없다', () => {
    renderHistory(historyItems(10));
    expect(historyTitles()).toHaveLength(10);
    expect(moreButton()).toBeNull();
  });

  it('정렬이나 검색어를 바꾸면 다시 10개부터 보인다', () => {
    renderHistory(historyItems(25));
    fireEvent.click(moreButton()!);
    fireEvent.change(screen.getByLabelText('정렬'), { target: { value: 'oldest' } });
    expect(historyTitles()).toHaveLength(10);
    expect(historyTitles()[0]).toBe('폼 25');
    fireEvent.click(moreButton()!);
    fireEvent.change(screen.getByLabelText('폼 검색'), { target: { value: '폼' } });
    expect(historyTitles()).toHaveLength(10);
  });

  it('주소로 고른 항목이 10개 밖이면 그 항목까지 보인다', () => {
    renderHistory(historyItems(25), 'r15');
    expect(historyTitles()).toHaveLength(15);
    expect(historyTitles()[14]).toBe('폼 15');
    fireEvent.click(moreButton()!);
    expect(historyTitles()).toHaveLength(25);
  });

  it('검색 결과가 없으면 안내를 보인다', () => {
    renderHistory(historyItems(3));
    fireEvent.change(screen.getByLabelText('폼 검색'), { target: { value: '없는 글자' } });
    expect(historyTitles()).toHaveLength(0);
    expect(screen.getByText('여기에 해당하는 폼이 없어요.')).toBeTruthy();
  });
});

describe('내가 만든 폼 더 보기', () => {
  const props = { load: 'ready' as const, onCreate: vi.fn(), onEdit: vi.fn(), onResults: vi.fn() };

  it('11개 이상이면 10개만 보이고, 누르면 20개까지 늘며 새 폼 상자는 맨 끝에 있다', () => {
    render(<CreatedPage {...props} forms={createdForms(25)} />);
    expect(createdTitles()).toHaveLength(10);
    fireEvent.click(moreButton()!);
    expect(createdTitles()).toHaveLength(20);
    fireEvent.click(moreButton()!);
    expect(createdTitles()).toHaveLength(25);
    expect(moreButton()).toBeNull();
    const cards = document.querySelectorAll('.creator-grid > .creator-card');
    expect(cards[cards.length - 1].classList.contains('dashed-card')).toBe(true);
  });

  it('정렬이나 검색어를 바꾸면 다시 10개부터 보인다', () => {
    render(<CreatedPage {...props} forms={createdForms(25)} />);
    fireEvent.click(moreButton()!);
    fireEvent.change(screen.getByLabelText('정렬'), { target: { value: 'responses' } });
    expect(createdTitles()).toHaveLength(10);
    expect(createdTitles()[0]).toBe('폼 25');
    fireEvent.click(moreButton()!);
    fireEvent.change(screen.getByLabelText('폼 검색'), { target: { value: '폼 1' } });
    // "폼 1"이 들어간 제목은 폼 10~19 열 개다.
    expect(createdTitles()).toHaveLength(10);
    expect(moreButton()).toBeNull();
  });

  it('검색 결과가 없으면 안내를 보이고 새 폼 상자는 그대로다', () => {
    render(<CreatedPage {...props} forms={createdForms(3)} />);
    fireEvent.change(screen.getByLabelText('폼 검색'), { target: { value: '없는 글자' } });
    expect(createdTitles()).toHaveLength(0);
    expect(screen.getByText('여기에 해당하는 폼이 없어요.')).toBeTruthy();
    expect(screen.getByText('새로운 폼을 만들어보세요')).toBeTruthy();
  });
});

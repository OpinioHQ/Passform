// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import React from 'react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { BuilderPage } from '../pages/BuilderPage';
import type { CreatorFormDefinition, FormDefinition, Question } from '../types/api';
import { emptyQuestion } from './formDefinition';
import { QuestionEditor } from './QuestionEditor';

/** 빌더의 섹션 머리(섹션 번호·문항 수)와 문항 머리 문구(#180, 동료 피드백 4번). */

const question = (id: string, note: string): Question => ({
  ...emptyQuestion(),
  question_id: id,
  question_note: note,
});

const definitionOf = (questions: Question[]): FormDefinition => ({
  title: '가상 폼',
  note: '',
  settings: { editable: false, cancellable: false, display: { default_mode: 'one_question' } },
  payment_link: null,
  consent_template_id: 'consent_default',
  note_attachments: [],
  sections: [{ section_id: 's1', title: '', questions }],
});

const initial = (def: FormDefinition): CreatorFormDefinition => ({
  ...def,
  status: 'draft',
  share_url: null,
  definition_version: null,
});

function renderEditor(q: Question, number: number) {
  render(
    <QuestionEditor
      definition={definitionOf([q])}
      question={q}
      number={number}
      canMoveUp={false}
      canMoveDown={false}
      onChange={vi.fn()}
      onEdit={vi.fn()}
      onMove={vi.fn()}
      onDuplicate={vi.fn()}
      onRemove={vi.fn()}
    />,
  );
}

window.scrollTo = vi.fn();

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  vi.unstubAllEnvs();
  vi.unstubAllGlobals();
});

describe('문항 머리', () => {
  it('문항 문구를 앞뒤 공백을 떼고 번호 옆에 보인다', () => {
    renderEditor(question('q3', '  지원 동기  '), 3);
    expect(screen.getByText('질문 03 · 지원 동기')).toBeTruthy();
  });

  it('문구가 공백뿐이면 번호만 보인다', () => {
    renderEditor(question('q3', '   '), 3);
    expect(screen.getByText('질문 03')).toBeTruthy();
    expect(screen.queryByText(/질문 03 ·/)).toBeNull();
  });

  it('기본 모드에서 문구를 바꾸면 머리도 바뀐다', () => {
    render(
      <BuilderPage
        formId="f1"
        initial={initial(definitionOf([question('q1', '')]))}
        templates={null}
      />,
    );
    expect(screen.getByText('질문 01')).toBeTruthy();
    fireEvent.change(screen.getByLabelText('질문 1 문구'), { target: { value: '지원 동기' } });
    expect(screen.getByText('질문 01 · 지원 동기')).toBeTruthy();
  });
});

describe('분기 규칙 설명', () => {
  it('물음표를 눌러야 설명이 보인다', () => {
    renderEditor(question('q1', '지원 동기'), 1);
    const help = screen.getByRole('button', { name: '질문 1 분기 규칙 설명' });
    const first = /위에서부터 검사해 처음 맞는 규칙 하나로 이동해요/;
    expect(screen.queryByText(first)).toBeNull();
    fireEvent.click(help);
    expect(help.getAttribute('aria-expanded')).toBe('true');
    expect(screen.getByText(first)).toBeTruthy();
    expect(
      screen.getByText(
        /맞는 규칙이 없으면 다음 문항으로 넘어가요. 섹션의 마지막 문항이면 다음 섹션으로, 폼의 마지막 문항이면 응답을 제출해요/,
      ),
    ).toBeTruthy();
    fireEvent.click(help);
    expect(screen.queryByText(first)).toBeNull();
  });
});

describe('섹션 머리', () => {
  it('섹션 번호와 문항 수를 보이고, 문항을 더하거나 빼면 수가 바뀐다', () => {
    render(
      <BuilderPage
        formId="f1"
        initial={initial(definitionOf([question('q1', '이름')]))}
        templates={null}
      />,
    );
    expect(screen.getByText('섹션 1 · 문항 1개')).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: '섹션 1에 문항 추가' }));
    fireEvent.click(screen.getByRole('button', { name: '섹션 1에 문항 추가' }));
    expect(screen.getByText('섹션 1 · 문항 3개')).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: '질문 2 삭제' }));
    expect(screen.getByText('섹션 1 · 문항 2개')).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: /섹션 추가/ }));
    expect(screen.getByText('섹션 2 · 문항 0개')).toBeTruthy();
    expect(screen.getByText('섹션 1 · 문항 2개')).toBeTruthy();
  });
});

describe('빠른 모드 폼 직접 편집', () => {
  it('같은 문항 편집 칸이라 문항 머리에 문구가 보인다', async () => {
    const draft = {
      ...initial(definitionOf([question('q1', '학과(전공)')])),
      title: '동아리 신청',
    };
    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string) => {
        const path = url.replace('http://api.test', '');
        let reply: { status: number; body?: unknown } = { status: 500 };
        if (path === '/me') reply = { status: 401 };
        else if (path === '/me/created-forms') reply = { status: 200, body: [] };
        else if (path === '/consent-templates')
          reply = {
            status: 200,
            body: [
              { consent_template_id: 'consent_default', purpose: '기본 목적', retention: '보유' },
            ],
          };
        else if (path === '/forms/f1/definition') reply = { status: 200, body: draft };
        else if (path.startsWith('/question-templates')) reply = { status: 200, body: [] };
        return new Response(reply.body === undefined ? '' : JSON.stringify(reply.body), {
          status: reply.status,
        });
      }),
    );
    vi.resetModules();
    vi.stubEnv('VITE_USE_API', 'true');
    vi.stubEnv('VITE_API_BASE_URL', 'http://api.test');
    const { App } = await import('../App');
    render(
      <React.StrictMode>
        <MemoryRouter initialEntries={['/creator/forms/f1/quick']}>
          <App />
        </MemoryRouter>
      </React.StrictMode>,
    );

    fireEvent.click(await screen.findByRole('button', { name: '4. 폼 미리보기' }));
    fireEvent.click(await screen.findByRole('button', { name: '폼 직접 편집' }));
    expect(screen.getByText('질문 01 · 학과(전공)')).toBeTruthy();
  });
});

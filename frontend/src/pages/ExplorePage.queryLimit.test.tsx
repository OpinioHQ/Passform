// @vitest-environment jsdom
import { cleanup, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it } from 'vitest';
import type { CreatorFormDefinition, FormResults } from '../types/api';
import { ExplorePage } from './ExplorePage';

afterEach(cleanup);

const definition: CreatorFormDefinition = {
  title: '동아리 모집',
  note: '',
  settings: {
    editable: true,
    cancellable: true,
    display: { default_mode: 'all_questions' },
    ai_summary: { enabled: false },
  },
  payment_link: null,
  consent_template_id: 'consent_basic',
  note_attachments: [],
  sections: [{ section_id: 's1', title: '', questions: [] }],
  status: 'open',
  share_url: null,
  definition_version: 1,
};

const results: FormResults = {
  response_count: 1,
  combined: { questions: [] },
  versions: [{ form_version: 1, response_count: 1, questions: [] }],
};

describe('탐색 질문 길이 상한 (#192)', () => {
  it('질문 입력칸은 서버 상한과 같은 500자까지만 받는다', () => {
    render(
      <ExplorePage
        definition={definition}
        results={results}
        analyze={() => Promise.reject(new Error('부르지 않는다'))}
        loadResponse={() => Promise.reject(new Error('부르지 않는다'))}
        onBuilder={() => {}}
        renderDashboard={({ aside }) => <>{aside}</>}
      />,
    );

    const input = screen.getByLabelText('응답에 대해 묻기') as HTMLInputElement;
    expect(input.maxLength).toBe(500);
  });
});

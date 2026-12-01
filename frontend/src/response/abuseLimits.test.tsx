// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '../api/client';
import { QuestionEditor } from '../builder/QuestionEditor';
import { emptyQuestion } from '../builder/formDefinition';
import { ResponsePage } from '../pages/ResponsePage';
import type { FormDefinition, PublicForm, Question } from '../types/api';
import { characterLimitOf, checkAnswer, DEFAULT_CHARACTER_LIMITS } from './answerCheck';
import * as fileDrafts from './fileDrafts';

// 제출 횟수·요청 크기·동시 업로드 한도의 안내와 글자 수 기본 상한(보안 감사 H-1·H-2).

function longAnswer(id: string, note: string, extra: Partial<Question> = {}): Question {
  return {
    question_id: id,
    template_id: null,
    question_note: note,
    question_type: 'long_answer',
    options: [],
    required: false,
    profile_key: null,
    attachments: [],
    branch_rules: [],
    ...extra,
  };
}

function formOf(questions: Question[], mode: 'all_questions' | 'one_question' = 'all_questions'): PublicForm {
  return {
    form_id: 'f1',
    definition_version: 1,
    title: '가상 폼',
    note: '',
    note_attachments: [],
    deadline: null,
    sections: [{ section_id: 's1', title: '기본', questions }],
    display: { default_mode: mode, allowed_modes: [mode] },
    payment_link: null,
    consent: {
      items: ['문항별 응답 내용'],
      purpose: '목적',
      retention: '보유',
      refusal_notice: '안내',
      ai_summary: null,
    },
  };
}

const agreeAndSubmit = () => {
  fireEvent.click(screen.getByLabelText(/개인정보 수집·이용에 동의합니다/));
  fireEvent.click(screen.getByRole('button', { name: /답변 제출/ }));
};

const textOf = (note: string) => screen.getByLabelText(note) as HTMLTextAreaElement;

function bigFile(name: string, size: number): File {
  const file = new File(['x'], name);
  Object.defineProperty(file, 'size', { value: size });
  return file;
}

beforeEach(() => {
  window.scrollTo = vi.fn();
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

describe('제출 한도 오류 안내', () => {
  it.each([
    ['too_many_requests', 429, '제출이 잠시 몰렸어요. 1분 뒤 다시 제출해 주세요.'],
    [
      'file_too_large',
      413,
      '한 문항의 파일 합계는 25MB까지, 한 번에 보내는 파일은 모두 합쳐 100MB까지예요.',
    ],
    ['request_too_large', 413, '보내는 내용이 너무 커요. 내용을 줄여 다시 시도해 주세요.'],
    [
      'storage_unavailable',
      503,
      '파일 저장소에 연결하지 못했어요. 쓴 답과 파일은 그대로 있으니 잠시 후 다시 시도해 주세요.',
    ],
  ])('%s(%i)면 정한 문구를 보이고 쓴 답을 그대로 둔다', async (code, status, text) => {
    const onSubmit = vi.fn().mockRejectedValue(new ApiError(status, { error: code }));
    render(
      <ResponsePage form={formOf([longAnswer('q1', '하고 싶은 말')])} onSubmit={onSubmit} saving={false} />,
    );
    fireEvent.change(textOf('하고 싶은 말'), { target: { value: '쓴 답' } });
    agreeAndSubmit();

    expect((await screen.findByText(text)).getAttribute('role')).toBe('alert');
    expect(textOf('하고 싶은 말').value).toBe('쓴 답');
  });

  it('제출 후 수정에서도 같은 문구를 보인다', async () => {
    const onSubmit = vi.fn().mockRejectedValue(new ApiError(413, { error: 'request_too_large' }));
    render(
      <ResponsePage
        form={formOf([longAnswer('q1', '하고 싶은 말')])}
        onSubmit={onSubmit}
        saving={false}
        editing={{ initialAnswers: { q1: '저장된 답' } }}
      />,
    );
    fireEvent.click(screen.getByRole('button', { name: /수정 저장/ }));
    await screen.findByText('보내는 내용이 너무 커요. 내용을 줄여 다시 시도해 주세요.');
    expect(textOf('하고 싶은 말').value).toBe('저장된 답');
  });

  it('보낼 파일 합계가 100,000,000바이트를 넘으면 보내지 않고 file_too_large 문구를 보인다', async () => {
    vi.spyOn(fileDrafts, 'saveFileDraft').mockResolvedValue(undefined);
    const questions = [1, 2, 3, 4, 5].map((n) =>
      longAnswer(`q${n}`, `파일 ${n}`, { allow_response_files: true }),
    );
    const onSubmit = vi.fn().mockResolvedValue(undefined);
    render(
      <ResponsePage
        form={formOf(questions)}
        onSubmit={onSubmit}
        saving={false}
        files={{ storageKey: null }}
      />,
    );
    // 문항마다 25MB 이하(문항별 사전 검사 통과)지만 다섯 개를 합치면 100,000,000바이트를 넘는다.
    for (const n of [1, 2, 3, 4, 5]) {
      fireEvent.change(screen.getByLabelText(`파일 ${n} 파일 첨부`), {
        target: { files: [bigFile(`${n}.zip`, 20_000_001)] },
      });
      await screen.findByText(`${n}.zip`, { exact: false });
    }
    agreeAndSubmit();

    await screen.findByText(
      '한 문항의 파일 합계는 25MB까지, 한 번에 보내는 파일은 모두 합쳐 100MB까지예요.',
    );
    expect(onSubmit).not.toHaveBeenCalled();
  });

  it('보낼 파일 합계가 정확히 100,000,000바이트면 보낸다', async () => {
    vi.spyOn(fileDrafts, 'saveFileDraft').mockResolvedValue(undefined);
    const questions = [1, 2, 3, 4].map((n) =>
      longAnswer(`q${n}`, `파일 ${n}`, { allow_response_files: true }),
    );
    const onSubmit = vi.fn().mockResolvedValue(undefined);
    render(
      <ResponsePage
        form={formOf(questions)}
        onSubmit={onSubmit}
        saving={false}
        files={{ storageKey: null }}
      />,
    );
    for (const n of [1, 2, 3, 4]) {
      fireEvent.change(screen.getByLabelText(`파일 ${n} 파일 첨부`), {
        target: { files: [bigFile(`${n}.zip`, 25_000_000)] },
      });
      await screen.findByText(`${n}.zip`, { exact: false });
    }
    agreeAndSubmit();

    await waitFor(() => expect(onSubmit).toHaveBeenCalled());
  });
});

describe('단답·장문 글자 수 기본 상한', () => {
  it('상한은 제작자 값과 기본 상한 중 작은 값이고, 수정 때 저장된 답과 같으면 제작자 값만 본다', () => {
    expect(DEFAULT_CHARACTER_LIMITS).toEqual({ short_answer: 1_000, long_answer: 20_000 });
    const free = longAnswer('q1', '장문');
    const creator = longAnswer('q2', '장문', { character_limit: 30_000 });
    const short = { ...free, question_type: 'short_answer' as const };
    expect(characterLimitOf(free)).toBe(20_000);
    expect(characterLimitOf(creator)).toBe(20_000);
    expect(characterLimitOf(short)).toBe(1_000);
    expect(characterLimitOf({ ...free, character_limit: 50 })).toBe(50);
    expect(characterLimitOf(free, true)).toBeNull();
    expect(characterLimitOf(creator, true)).toBe(30_000);
    expect(checkAnswer(short, '가'.repeat(1_000))).toBeNull();
    expect(checkAnswer(short, '가'.repeat(1_001))).toBe('character_limit_exceeded');
    const stored = '가'.repeat(25_000);
    expect(checkAnswer(free, stored, stored)).toBeNull();
    expect(checkAnswer(free, `${stored}가`, stored)).toBe('character_limit_exceeded');
  });

  it('제작자 값이 없는 장문에 20,001자를 넣고 제출하면 문항 아래에 알리고 현재/상한 표시는 새로 생기지 않는다', async () => {
    const onSubmit = vi.fn().mockResolvedValue(undefined);
    const { container } = render(
      <ResponsePage form={formOf([longAnswer('q1', '하고 싶은 말')])} onSubmit={onSubmit} saving={false} />,
    );
    fireEvent.change(textOf('하고 싶은 말'), { target: { value: '가'.repeat(20_001) } });
    expect(container.querySelector('.field-count')).toBeNull();
    agreeAndSubmit();

    expect((await screen.findByText('최대 20,000자까지 입력할 수 있어요.')).id).toBe('error-q1');
    expect(onSubmit).not.toHaveBeenCalled();
    expect(container.querySelector('.field-count')).toBeNull();
  });

  it('한 질문씩 보기에서는 "다음"을 누를 때 알린다', async () => {
    render(
      <ResponsePage
        form={formOf([{ ...longAnswer('q1', '이름'), question_type: 'short_answer' }, longAnswer('q2', '소감')], 'one_question')}
        onSubmit={vi.fn()}
        saving={false}
      />,
    );
    fireEvent.click(screen.getByRole('button', { name: /시작하기/ }));
    fireEvent.change(screen.getByLabelText('이름'), { target: { value: '가'.repeat(1_001) } });
    fireEvent.click(screen.getByRole('button', { name: /다음/ }));

    await screen.findByText('최대 1,000자까지 입력할 수 있어요.');
    expect(screen.queryByLabelText('소감')).toBeNull();
  });

  it('제작자 값이 30,000인 장문은 상한을 20,000으로 보인다', () => {
    render(
      <ResponsePage
        form={formOf([longAnswer('q1', '하고 싶은 말', { character_limit: 30_000 })])}
        onSubmit={vi.fn()}
        saving={false}
      />,
    );
    fireEvent.change(textOf('하고 싶은 말'), { target: { value: '가'.repeat(10) } });
    expect(screen.getByLabelText('글자 수 10/20,000')).toBeTruthy();
  });

  it('제출 후 수정 화면에서 저장된 25,000자 답을 그대로 두면 막지 않고, 고치면 막는다', async () => {
    const stored = '가'.repeat(25_000);
    const onSubmit = vi.fn().mockResolvedValue(undefined);
    render(
      <ResponsePage
        form={formOf([longAnswer('q1', '하고 싶은 말'), longAnswer('q2', '덧붙일 말')])}
        onSubmit={onSubmit}
        saving={false}
        editing={{ initialAnswers: { q1: stored, q2: '처음' } }}
      />,
    );
    fireEvent.change(textOf('덧붙일 말'), { target: { value: '고침' } });
    fireEvent.click(screen.getByRole('button', { name: /수정 저장/ }));
    await waitFor(() => expect(onSubmit).toHaveBeenCalledTimes(1));

    fireEvent.change(textOf('하고 싶은 말'), { target: { value: `${stored}가` } });
    fireEvent.click(screen.getByRole('button', { name: /수정 저장/ }));
    await screen.findByText('최대 20,000자까지 입력할 수 있어요.');
    expect(onSubmit).toHaveBeenCalledTimes(1);
  });
});

describe('빌더의 최대 글자 수 칸', () => {
  const definitionOf = (questions: Question[]): FormDefinition => ({
    title: '가상 폼',
    note: '',
    settings: { editable: false, cancellable: false, display: { default_mode: 'one_question' } },
    payment_link: null,
    consent_template_id: 'consent_default',
    note_attachments: [],
    sections: [{ section_id: 's1', title: '', questions }],
  });

  function renderEditor(question: Question) {
    const onChange = vi.fn();
    render(
      <QuestionEditor
        definition={definitionOf([question])}
        question={question}
        number={1}
        canMoveUp={false}
        canMoveDown={false}
        onChange={onChange}
        onEdit={vi.fn()}
        onMove={vi.fn()}
        onDuplicate={vi.fn()}
        onRemove={vi.fn()}
      />,
    );
    const field = screen.getByLabelText('최대 글자 수 (선택)') as HTMLInputElement;
    return { onChange, field };
  }

  it.each([
    ['long_answer', 20_000],
    ['short_answer', 1_000],
  ] as const)('%s는 기본 상한 %i를 넘는 값을 받지 않는다', (type, max) => {
    const { onChange, field } = renderEditor({
      ...emptyQuestion(),
      question_id: 'q1',
      question_note: '문항',
      question_type: type,
    });
    expect(field.max).toBe(String(max));

    fireEvent.change(field, { target: { value: String(max + 1) } });
    expect(onChange).not.toHaveBeenCalled();

    fireEvent.change(field, { target: { value: String(max) } });
    expect((onChange.mock.calls[0][0] as Question).character_limit).toBe(max);
  });
});

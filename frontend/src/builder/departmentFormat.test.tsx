// @vitest-environment jsdom
/**
 * 단답형의 학과 입력 형식. 다른 형식과 같은 본인 정보 규칙을 따른다(AC72, AC79):
 * "응답자 본인의 학과인가요?"를 묻고 기본은 "아니요", "예"일 때만 `profile_key: department`.
 * 문구·형식을 바꾸면 지우고, 복제본·추천 문항은 null로 시작한다. 동의 항목은 "학과"다(AC13).
 */
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import React from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { FormDefinition, Question } from '../types/api';
import {
  duplicateQuestion,
  duplicateSection,
  emptyQuestion,
  setInputFormat,
  setOwnInfo,
  setQuestionNote,
  setQuestionType,
  toPreviewForm,
} from './formDefinition';
import { QuestionEditor } from './QuestionEditor';
import { questionFromTemplate } from './quickMode';

afterEach(cleanup);

const base: Question = { ...emptyQuestion(), question_id: 'q1', question_note: '학과' };
const department = setInputFormat(base, 'department');
const ownDepartment = setOwnInfo(department, true);

const definitionOf = (questions: Question[]): FormDefinition => ({
  title: '가상 폼',
  note: '',
  settings: { editable: false, cancellable: false, display: { default_mode: 'one_question' } },
  payment_link: null,
  consent_template_id: 'consent_default',
  note_attachments: [],
  sections: [{ section_id: 's1', title: '', questions }],
});

const allQuestions = (def: FormDefinition) => def.sections.flatMap((s) => s.questions);

/** 편집 칸을 실제로 바꿔 가며 마지막 문항 값을 돌려준다. */
function renderEditor(initial: Question) {
  let latest = initial;
  function Harness() {
    const [q, setQ] = React.useState(initial);
    return (
      <QuestionEditor
        definition={definitionOf([q])}
        question={q}
        number={1}
        canMoveUp={false}
        canMoveDown={false}
        onChange={(next) => {
          latest = next;
          setQ(next);
        }}
        onEdit={vi.fn()}
        onMove={vi.fn()}
        onDuplicate={vi.fn()}
        onRemove={vi.fn()}
      />
    );
  }
  render(<Harness />);
  return () => latest;
}

describe('학과 형식의 본인 정보 키 (AC72, AC79)', () => {
  it('학과 형식을 고르면 기본은 "아니요"(null)이고 "예"면 department다', () => {
    expect(department.input_format).toEqual({ kind: 'department' });
    expect(department.profile_key).toBeNull();
    expect(ownDepartment.profile_key).toBe('department');
    expect(setOwnInfo(ownDepartment, false).profile_key).toBeNull();
  });

  it('문구를 바꾸면 "예"로 고른 키를 지운다', () => {
    expect(setQuestionNote(ownDepartment, '소속 학과').profile_key).toBeNull();
  });

  it('형식을 바꾸거나 빼거나 유형을 바꾸면 null이다', () => {
    expect(setInputFormat(ownDepartment, 'name').profile_key).toBeNull();
    expect(setInputFormat(ownDepartment, null).profile_key).toBeNull();
    const changed = setQuestionType(ownDepartment, 'long_answer');
    expect(changed.input_format).toBeUndefined();
    expect(changed.profile_key).toBeNull();
  });

  it('문항·섹션 복제본은 형식을 복사하고 키는 null이며 원본은 그대로다', () => {
    const def = definitionOf([ownDepartment]);
    const copiedQuestion = allQuestions(duplicateQuestion(def, 's1', 'q1'));
    const copiedSection = allQuestions(duplicateSection(def, 's1'));

    expect(copiedQuestion.map((q) => q.profile_key)).toEqual(['department', null]);
    expect(copiedQuestion[1].input_format).toEqual({ kind: 'department' });
    expect(copiedSection.map((q) => q.profile_key)).toEqual(['department', null]);
    expect(copiedSection[1].input_format).toEqual({ kind: 'department' });
  });

  it('학과 형식 추천 문항도 null로 시작한다 (AC7)', () => {
    const fromTemplate = questionFromTemplate({
      template_id: 't1',
      question_note: '학과',
      question_type: 'short_answer',
      options: [],
      input_format: { kind: 'department' },
    });
    expect(fromTemplate.input_format).toEqual({ kind: 'department' });
    expect(fromTemplate.profile_key).toBeNull();
  });
});

describe('빌더 편집 칸', () => {
  it('학과 형식을 고르면 "응답자 본인의 학과인가요?"를 "아니요"로 묻고, "예"면 department다', () => {
    const latest = renderEditor(base);
    fireEvent.change(screen.getByLabelText('입력 형식'), { target: { value: 'department' } });

    expect(screen.getByText('응답자 본인의 학과인가요?')).toBeTruthy();
    expect((screen.getByRole('radio', { name: '아니요' }) as HTMLInputElement).checked).toBe(true);
    expect(latest().profile_key).toBeNull();

    fireEvent.click(screen.getByRole('radio', { name: '예' }));
    expect(latest().profile_key).toBe('department');
  });

  it('"예"로 고른 뒤 문구를 바꾸면 선택을 지우고 다시 확인하라고 알린다', () => {
    const latest = renderEditor(ownDepartment);
    fireEvent.change(screen.getByLabelText('질문 1 문구'), { target: { value: '소속 학과' } });

    expect(latest().profile_key).toBeNull();
    expect(screen.getByText(/선택을 지웠어요/)).toBeTruthy();
    expect((screen.getByRole('radio', { name: '아니요' }) as HTMLInputElement).checked).toBe(true);
  });

  it('형식 목록에 "학과"가 있고 고정 안내 문구는 그대로다', () => {
    renderEditor(base);
    expect(screen.getByRole('option', { name: '학과' })).toBeTruthy();
    expect(
      screen.getByText(
        '이름·연락처·주소·학번·이메일처럼 개인정보를 묻는 문항에는 입력 형식을 지정해 주세요.',
      ),
    ).toBeTruthy();
  });
});

describe('미리보기의 동의 항목 (AC13)', () => {
  it('학과 형식 문항이 둘이어도 "학과"가 한 번만 나오고 본인 정보 여부와 무관하다', () => {
    const def = duplicateQuestion(definitionOf([ownDepartment]), 's1', 'q1');
    expect(toPreviewForm(def, null).consent.items).toEqual(['학과']);
    expect(toPreviewForm(definitionOf([department]), null).consent.items).toEqual(['학과']);
  });
});

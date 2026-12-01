/**
 * "다음"과 "제출"을 누를 때 화면이 먼저 알려 주는 검사. 서버 `AnswerValidator`(SPEC 5절 161~166행)와 같은 기준을 쓰지만
 * 판정은 서버가 한다. 화면을 통과해도 서버가 거부하면 서버 응답을 따른다.
 */
import type { AnswerValue, InputFormatKind, Question } from '../types/api';
import { answerValues } from './responsePath';

export type AnswerProblem =
  'required_missing' | 'invalid_input_format_value' | 'invalid_option' | 'character_limit_exceeded';

const isChoice = (question: Question) =>
  question.question_type !== 'short_answer' && question.question_type !== 'long_answer';

/** 서버 `present`와 같다. 선택형은 빈 값·빈 배열만, 주관식은 공백만 있어도 비운 답이다. */
export function isAnswered(question: Question, value: AnswerValue | undefined): boolean {
  if (value === undefined) return false;
  if (!isChoice(question)) return answerValues(value).length > 0;
  return Array.isArray(value) ? value.length > 0 : value !== '';
}

function digits(value: string): string | null {
  const number = value.replace(/[\s-]/g, '');
  return /^[0-9]+$/.test(number) ? number : null;
}

function validDate(value: string): boolean {
  const match = /^([0-9]{4})-([0-9]{2})-([0-9]{2})$/.exec(value);
  if (!match) return false;
  const [year, month, day] = match.slice(1).map(Number);
  const date = new Date(Date.UTC(year, month - 1, day));
  return (
    date.getUTCFullYear() === year && date.getUTCMonth() === month - 1 && date.getUTCDate() === day
  );
}

/** 서버 `normalize`가 값을 받아들이는지. */
export function formatAccepts(kind: InputFormatKind, value: string): boolean {
  switch (kind) {
    case 'name':
    case 'address':
    case 'student_id':
    case 'department':
      return true;
    case 'mobile_phone': {
      const number = digits(value);
      if (number === null) return false;
      return number.startsWith('010') ? number.length === 11 : /^01[16-9][0-9]{7,8}$/.test(number);
    }
    case 'landline_phone': {
      const number = digits(value);
      return number !== null && number.length >= 9 && number.length <= 11;
    }
    case 'email':
      return /^[^\s@]+@[^\s@.]+(\.[^\s@.]+)+$/.test(value.trim());
    case 'date':
      return validDate(value);
  }
}

/**
 * 제작자가 글자 수를 정하지 않아도 걸리는 기본 상한. 서버 `AnswerValidator`의 `SHORT_ANSWER_LIMIT`·`LONG_ANSWER_LIMIT`와 같은 값이다.
 * 빌더의 최대 글자 수 칸도 이 값을 넘는 수를 받지 않는다.
 */
export const DEFAULT_CHARACTER_LIMITS = { short_answer: 1_000, long_answer: 20_000 } as const;

/**
 * 이 문항의 글자 수 상한: 제작자 값(`character_limit`)과 기본 상한 중 작은 값. 상한 표시·판정·안내 문구가 모두 이 값을 쓴다.
 * `unchanged`(제출 후 수정에서 저장된 답과 글자까지 같은 답)면 제작자 값만 본다. 서버와 같은 규칙이다. 선택형은 `null`.
 */
export function characterLimitOf(question: Question, unchanged = false): number | null {
  const creator = question.character_limit ?? null;
  if (question.question_type !== 'short_answer' && question.question_type !== 'long_answer') {
    return null;
  }
  if (unchanged) return creator;
  const fallback = DEFAULT_CHARACTER_LIMITS[question.question_type];
  return creator === null ? fallback : Math.min(creator, fallback);
}

/** 제출 후 수정에서 저장된 답과 글자까지 같은 답인지. 새 제출에는 저장된 답이 없다. */
export function isUnchanged(value: AnswerValue | undefined, stored: AnswerValue | undefined): boolean {
  return typeof value === 'string' && typeof stored === 'string' && value === stored;
}

/**
 * 서버와 같은 순서(필수 → 선택지 → 형식 → 글자 수)로 문항 하나의 첫 문제를 돌려준다.
 * `stored`는 제출 후 수정에서 그 문항의 저장된 답이다.
 */
export function checkAnswer(
  question: Question,
  value: AnswerValue | undefined,
  stored?: AnswerValue,
): AnswerProblem | null {
  if (!isAnswered(question, value)) return question.required ? 'required_missing' : null;
  const raw = Array.isArray(value) ? value : [value as string];
  if (isChoice(question) && !raw.every((item) => question.options.includes(item)))
    return 'invalid_option';
  const text = raw[0];
  if (question.input_format && !formatAccepts(question.input_format.kind, text)) {
    return 'invalid_input_format_value';
  }
  // 서버 `String.length()`와 같은 UTF-16 길이다. 공백·줄바꿈도 1자로 센다.
  const limit = characterLimitOf(question, isUnchanged(value, stored));
  if (limit !== null && text.length > limit) return 'character_limit_exceeded';
  return null;
}

const formatHints: Record<InputFormatKind, { sentence: string; example?: string }> = {
  name: { sentence: '이름을 입력해 주세요.' },
  address: { sentence: '주소를 한 칸에 입력해 주세요.' },
  student_id: { sentence: '학번을 입력해 주세요.' },
  department: { sentence: '학과를 입력해 주세요.' },
  mobile_phone: { sentence: '휴대전화 번호를 입력해 주세요.', example: '010-1234-5678' },
  landline_phone: { sentence: '전화번호를 입력해 주세요.', example: '02-123-4567' },
  email: { sentence: '이메일을 입력해 주세요.', example: 'name@example.com' },
  date: { sentence: '날짜를 YYYY-MM-DD 형식으로 입력해 주세요.', example: '2026-11-20' },
};

/**
 * 360px 폭의 입력란 안에서 문장 전체가 잘리는 형식. 이 형식은 placeholder에 예시만 쓴다.
 * 실제 브라우저 360px 폭에서 재서 형식마다 고정했다(docs/prompts/delegation_format_hint_placeholder.md).
 */
const exampleOnlyKinds: ReadonlySet<InputFormatKind> = new Set<InputFormatKind>([
  'mobile_phone',
  'landline_phone',
  'email',
  'date',
]);

/** 형식 안내 문장 전체(AC73). 형식 오류 문구에도 그대로 들어간다. */
export function formatHint(kind: InputFormatKind): string {
  const { sentence, example } = formatHints[kind];
  return example ? `${sentence} 예: ${example}` : sentence;
}

/** 입력란 안에 보이는 형식 안내. 잘리는 형식은 예시만, 나머지는 `formatHint` 그대로다. */
export function formatPlaceholder(kind: InputFormatKind): string {
  const { example } = formatHints[kind];
  return example && exampleOnlyKinds.has(kind) ? `예: ${example}` : formatHint(kind);
}

/** `unchanged`는 `characterLimitOf`와 같다. 글자 수 안내의 상한도 같은 함수로 정한다. */
export function problemMessage(
  question: Question,
  problem: AnswerProblem,
  unchanged = false,
): string {
  switch (problem) {
    case 'required_missing':
      return '필수 문항이에요. 답을 입력해 주세요.';
    case 'invalid_option':
      return '보기에 있는 선택지를 골라 주세요.';
    case 'invalid_input_format_value':
      return question.input_format
        ? `형식이 맞지 않아요. ${formatHint(question.input_format.kind)}`
        : '형식이 맞지 않아요.';
    case 'character_limit_exceeded': {
      const limit = characterLimitOf(question, unchanged) ?? question.character_limit ?? 0;
      return `최대 ${limit.toLocaleString('ko-KR')}자까지 입력할 수 있어요.`;
    }
  }
}

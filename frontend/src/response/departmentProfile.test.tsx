// @vitest-environment jsdom
/**
 * 프로필 추가 팝업(개인·학교)과 학과 형식 문항의 자동채우기 화면. `VITE_USE_API=true`로 앱을 열고 서버는 fetch 모의로 대신한다.
 * 근거 AC는 AC3·AC6이다. 저장 항목 7개와 API는 바뀌지 않고 편집기에 보이는 칸만 다르다.
 */
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { PublicForm, Question } from '../types/api';

type Reply = { status: number; body?: unknown };
type Handler = (method: string, path: string, body: unknown) => Reply | undefined;
let fetchMock: ReturnType<typeof vi.fn>;

beforeEach(() => {
  window.scrollTo = vi.fn();
  localStorage.clear();
});

afterEach(() => {
  cleanup();
  vi.unstubAllEnvs();
  vi.unstubAllGlobals();
  vi.resetModules();
});

async function openLive(path: string, handler: Handler) {
  vi.resetModules();
  vi.stubEnv('VITE_USE_API', 'true');
  vi.stubEnv('VITE_API_BASE_URL', 'http://api.test');
  fetchMock = vi.fn((url: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET';
    const body = init?.body ? JSON.parse(String(init.body)) : undefined;
    const reply = handler(method, url.replace('http://api.test', ''), body) ?? {
      status: 404,
      body: { error: 'not_found' },
    };
    return Promise.resolve(
      new Response(reply.body === undefined ? null : JSON.stringify(reply.body), {
        status: reply.status,
      }),
    );
  });
  vi.stubGlobal('fetch', fetchMock);
  const { App } = await import('../App');
  return render(
    <MemoryRouter initialEntries={[path]}>
      <App />
    </MemoryRouter>,
  );
}

const calls = (method: string, path: string) =>
  fetchMock.mock.calls
    .map((call) => call as [string, RequestInit | undefined])
    .filter(([url, init]) => (init?.method ?? 'GET') === method && url === `http://api.test${path}`)
    .map(([, init]) => (init?.body ? JSON.parse(String(init.body)) : undefined));

const ME = {
  user_id: 'u1',
  name: '실제 사용자',
  email: 'real@example.com',
  deadline_reminder: true,
};

const PERSONAL_LABELS = ['이름', '생년월일', '휴대전화', '이메일', '주소'];
const SCHOOL_LABELS = [...PERSONAL_LABELS, '학번', '학과'];

/** 편집기의 항목 칸 이름(프로필 이름 칸 제외)을 화면 순서대로 돌려준다. */
const shownFields = () =>
  screen
    .getAllByRole('textbox')
    .map((input) => input.closest('label')?.querySelector('span')?.textContent ?? '')
    .filter((label) => label !== '프로필 이름');

function profileServer(initial: unknown[]): Handler {
  let list = [...initial];
  return (method, path, body) => {
    if (path === '/me') return { status: 200, body: ME };
    if (method === 'GET' && path === '/me/profiles') return { status: 200, body: list };
    if (method === 'POST' && path === '/me/profiles') {
      list = [{ profile_id: `p${list.length + 1}`, ...(body as object) }, ...list];
      return { status: 201, body: { profile_id: `p${list.length}` } };
    }
    if (method === 'PUT' && path.startsWith('/me/profiles/')) return { status: 200 };
    return undefined;
  };
}

async function openPicker() {
  await openLive('/me/profile', profileServer([]));
  fireEvent.click(await screen.findByRole('button', { name: '프로필 추가' }));
  return screen.findByRole('dialog');
}

describe('프로필 추가 팝업', () => {
  it('"프로필 추가"를 누르면 개인·학교 두 버튼과 닫기만 있는 팝업이 뜬다', async () => {
    const dialog = await openPicker();

    const names = within(dialog)
      .getAllByRole('button')
      .map((button) => button.getAttribute('aria-label') ?? button.textContent);
    expect(names).toEqual(['닫기', '개인', '학교']);
    expect(dialog.closest('.modal-scrim')).toBeTruthy();
    expect(dialog.classList.contains('modal')).toBe(true);
    expect(screen.queryByLabelText('프로필 이름')).toBeNull();
  });

  it('"개인"을 고르면 이름·생년월일·휴대전화·이메일·주소 5칸만 보인다', async () => {
    await openPicker();
    fireEvent.click(screen.getByRole('button', { name: '개인' }));

    expect(await screen.findByLabelText('프로필 이름')).toBeTruthy();
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(shownFields()).toEqual(PERSONAL_LABELS);
    expect(screen.queryByLabelText('학번')).toBeNull();
    expect(screen.queryByLabelText('학과')).toBeNull();
  });

  it('"학교"를 고르면 개인 5칸과 학번·학과 7칸이 보이고 학과를 저장한다', async () => {
    await openPicker();
    fireEvent.click(screen.getByRole('button', { name: '학교' }));

    expect(shownFields()).toEqual(SCHOOL_LABELS);
    expect(((await screen.findByLabelText('프로필 이름')) as HTMLInputElement).value).toBe('');
    fireEvent.change(screen.getByLabelText('프로필 이름'), { target: { value: '학교' } });
    fireEvent.change(screen.getByLabelText('학과'), { target: { value: ' 소프트웨어학과 ' } });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    expect(await screen.findByRole('heading', { name: '학교' })).toBeTruthy();
    expect(calls('POST', '/me/profiles')).toEqual([
      { label: '학교', personal_info: { department: '소프트웨어학과' } },
    ]);
  });

  it('닫기를 누르면 팝업이 닫히고 편집기가 열리지 않는다', async () => {
    await openPicker();
    fireEvent.click(screen.getByRole('button', { name: '닫기' }));

    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(screen.queryByLabelText('프로필 이름')).toBeNull();
    expect(screen.getByRole('button', { name: '프로필 추가' })).toBeTruthy();
  });

  it('팝업을 열면 포커스가 "개인" 버튼에 있고, 바로 Esc를 누르면 닫힌다', async () => {
    await openPicker();
    const focused = document.activeElement as HTMLElement;
    expect(focused).toBe(screen.getByRole('button', { name: '개인' }));

    fireEvent.keyDown(focused, { key: 'Escape' });
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(screen.queryByLabelText('프로필 이름')).toBeNull();
  });

  it('Esc 키로도 닫히고 편집기가 열리지 않는다', async () => {
    const dialog = await openPicker();
    fireEvent.keyDown(dialog, { key: 'Escape' });

    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(screen.queryByLabelText('프로필 이름')).toBeNull();
  });
});

describe('기존 프로필 수정', () => {
  it('학과 값이 있는 프로필은 팝업 없이 7칸으로 연다', async () => {
    await openLive(
      '/me/profile',
      profileServer([
        { profile_id: 'p1', label: '학교', personal_info: { department: '소프트웨어학과' } },
      ]),
    );
    fireEvent.click(await screen.findByRole('button', { name: '학교 수정' }));

    expect(screen.queryByRole('dialog')).toBeNull();
    expect(shownFields()).toEqual(SCHOOL_LABELS);
    expect((screen.getByLabelText('학과') as HTMLInputElement).value).toBe('소프트웨어학과');
  });

  it('학번만 있는 프로필도 7칸으로 연다', async () => {
    await openLive(
      '/me/profile',
      profileServer([{ profile_id: 'p1', label: '학번만', personal_info: { student_id: '2026' } }]),
    );
    fireEvent.click(await screen.findByRole('button', { name: '학번만 수정' }));

    expect(shownFields()).toEqual(SCHOOL_LABELS);
  });

  it('학번·학과가 없는 프로필은 5칸으로 연다', async () => {
    await openLive(
      '/me/profile',
      profileServer([{ profile_id: 'p1', label: '개인', personal_info: { name: '김가상' } }]),
    );
    fireEvent.click(await screen.findByRole('button', { name: '개인 수정' }));

    expect(screen.queryByRole('dialog')).toBeNull();
    expect(shownFields()).toEqual(PERSONAL_LABELS);
  });
});

const profileOf = (index: number) => ({
  profile_id: `p${index}`,
  label: `프로필 ${index}`,
  personal_info: { name: '김가상' },
});
const manyProfiles = (count: number) => Array.from({ length: count }, (_, i) => profileOf(i + 1));

describe('프로필 화면 모양', () => {
  it('저장한 프로필 목록은 2열 격자 안에 있다', async () => {
    await openLive('/me/profile', profileServer(manyProfiles(3)));
    const card = (await screen.findByRole('heading', { name: '프로필 1' })).closest(
      '.profile-card',
    );

    const grid = card?.parentElement;
    expect(grid?.classList.contains('profile-grid')).toBe(true);
    expect(grid?.querySelectorAll('.profile-card')).toHaveLength(3);
  });

  it('팝업의 개인·학교 버튼은 둘 다 같은 기본(검은) 버튼이다', async () => {
    await openPicker();
    for (const name of ['개인', '학교']) {
      const button = screen.getByRole('button', { name });
      expect(button.classList.contains('btn-primary')).toBe(true);
      expect(button.classList.contains('btn-secondary')).toBe(false);
    }
  });

  it('새 프로필을 만드는 동안에는 기존 프로필 목록이 보이지 않고, 취소하면 다시 보인다', async () => {
    await openLive('/me/profile', profileServer(manyProfiles(2)));
    expect(await screen.findByRole('heading', { name: '프로필 1' })).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: '프로필 추가' }));
    fireEvent.click(await screen.findByRole('button', { name: '개인' }));

    expect(await screen.findByRole('heading', { name: '새 프로필' })).toBeTruthy();
    expect(screen.queryByRole('heading', { name: '프로필 1' })).toBeNull();
    expect(screen.queryByRole('heading', { name: '프로필 2' })).toBeNull();

    fireEvent.click(screen.getByRole('button', { name: '취소' }));
    expect(await screen.findByRole('heading', { name: '프로필 1' })).toBeTruthy();
  });

  it('기존 프로필을 수정할 때는 목록이 그대로 보인다', async () => {
    await openLive('/me/profile', profileServer(manyProfiles(2)));
    fireEvent.click(await screen.findByRole('button', { name: '프로필 1 수정' }));

    expect(await screen.findByRole('heading', { name: '프로필 수정' })).toBeTruthy();
    expect(screen.getByRole('heading', { name: '프로필 2' })).toBeTruthy();
  });
});

describe('프로필 개수 상한(20개)', () => {
  it('19개면 추가할 수 있다', async () => {
    await openLive('/me/profile', profileServer(manyProfiles(19)));
    const add = (await screen.findByRole('button', { name: '프로필 추가' })) as HTMLButtonElement;

    expect(add.disabled).toBe(false);
    expect(screen.queryByText(/20개까지/)).toBeNull();
  });

  it('20개면 "프로필 추가"가 꺼지고 안내가 보이며 팝업이 뜨지 않는다', async () => {
    await openLive('/me/profile', profileServer(manyProfiles(20)));
    const add = (await screen.findByRole('button', { name: '프로필 추가' })) as HTMLButtonElement;

    expect(add.disabled).toBe(true);
    expect(screen.getByText(/프로필은 20개까지 만들 수 있어요/)).toBeTruthy();
    fireEvent.click(add);
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('서버가 상한으로 거절하면 이유를 안내하고 입력을 유지한다', async () => {
    const base = profileServer([]);
    await openLive('/me/profile', (method, path, body) =>
      method === 'POST' && path === '/me/profiles'
        ? {
            status: 400,
            body: { error: 'invalid_request', reason: 'profile_limit_reached', limit: 20 },
          }
        : base(method, path, body),
    );
    fireEvent.click(await screen.findByRole('button', { name: '프로필 추가' }));
    fireEvent.click(await screen.findByRole('button', { name: '개인' }));
    fireEvent.change(await screen.findByLabelText('프로필 이름'), {
      target: { value: '스물한째' },
    });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    expect(await screen.findByRole('alert')).toBeTruthy();
    expect(screen.getByRole('alert').textContent).toContain('20개까지');
    expect((screen.getByLabelText('프로필 이름') as HTMLInputElement).value).toBe('스물한째');
  });
});

const question = (id: string, note: string, extra: Partial<Question> = {}): Question => ({
  question_id: id,
  template_id: null,
  question_note: note,
  question_type: 'short_answer',
  options: [],
  required: false,
  profile_key: null,
  attachments: [],
  branch_rules: [],
  ...extra,
});

const departmentForm: PublicForm = {
  form_id: 'f1',
  definition_version: 1,
  title: '동아리 신청',
  note: '',
  note_attachments: [],
  deadline: null,
  display: { default_mode: 'all_questions', allowed_modes: ['one_question', 'all_questions'] },
  payment_link: null,
  consent: {
    items: ['학과', '문항별 응답 내용'],
    purpose: '신청 확인',
    retention: '학기 종료 후 삭제',
    refusal_notice: '동의하지 않으면 제출할 수 없습니다.',
    ai_summary: null,
  },
  sections: [
    {
      section_id: 's1',
      title: '신청',
      questions: [
        question('q1', '학과', { input_format: { kind: 'department' }, profile_key: 'department' }),
        question('q2', '복수전공 학과', {
          input_format: { kind: 'department' },
          profile_key: 'department',
        }),
        question('q3', '지원 동기'),
      ],
    },
  ],
};

describe('응답 화면의 학과 자동채우기 (AC6)', () => {
  it('학교 프로필로 채우면 본인 학과로 확인한 두 학과 문항에 제안값이 들어간다', async () => {
    await openLive('/f/s1', (method, path) => {
      if (path === '/me') return { status: 200, body: ME };
      if (method === 'GET' && path === '/f/s1') return { status: 200, body: departmentForm };
      if (method === 'GET' && path === '/me/profiles') {
        return {
          status: 200,
          body: [
            { profile_id: 'p1', label: '학교', personal_info: { department: '소프트웨어학과' } },
          ],
        };
      }
      if (method === 'POST' && path === '/forms/f1/autofill') {
        return {
          status: 200,
          body: {
            answers: [
              { question_id: 'q1', value: '소프트웨어학과' },
              { question_id: 'q2', value: '소프트웨어학과' },
            ],
            unfilled: ['q3'],
          },
        };
      }
      return undefined;
    });

    fireEvent.click(await screen.findByRole('button', { name: '내 정보로 채우기' }));
    fireEvent.change(await screen.findByLabelText('채울 프로필'), { target: { value: 'p1' } });
    fireEvent.click(screen.getByRole('button', { name: '채우기' }));

    await waitFor(() =>
      expect((screen.getByLabelText('학과') as HTMLInputElement).value).toBe('소프트웨어학과'),
    );
    expect((screen.getByLabelText('복수전공 학과') as HTMLInputElement).value).toBe(
      '소프트웨어학과',
    );
    expect(screen.getByTestId('suggested-q1')).toBeTruthy();
    expect(screen.getByTestId('suggested-q2')).toBeTruthy();
    expect(calls('POST', '/forms/f1/autofill')).toEqual([{ profile_id: 'p1' }]);
  });
});

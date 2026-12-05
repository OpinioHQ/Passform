// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '../api/client';
import { friendlyError } from '../builder/messages';
import { analyzeErrorMessage } from '../explore/exploreView';
import { ExplorePage } from '../pages/ExplorePage';
import { changeErrorText } from '../response/changeErrors';
import type { CreatorFormDefinition } from '../types/api';
import { trialLimitMessage } from './trialLimit';

// 공모전 기간 한정 로그인 없는 체험(SPEC 4절, AC96)의 화면 쪽. 서버 응답은 fetch 모의로 정한다.

const trialMe = {
  user_id: 't1',
  name: '체험 사용자',
  email: 'guest+t1@passform.invalid',
  deadline_reminder: true,
};
const googleMe = {
  user_id: 'u1',
  name: '가상 사용자',
  email: 'virtual@example.com',
  deadline_reminder: true,
};

type Reply = { status: number; body?: unknown };
type Handler = (method: string, path: string) => Reply | undefined;

function stubApi(handler: Handler) {
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET';
    const path = url.replace('http://api.test', '');
    const reply = handler(method, path) ?? { status: 500 };
    return Promise.resolve(
      new Response(reply.body === undefined ? '' : JSON.stringify(reply.body), {
        status: reply.status,
      }),
    );
  });
  vi.stubGlobal('fetch', fetchMock);
  const calls = (method: string, path: string) =>
    fetchMock.mock.calls.filter(
      ([url, init]) => url === `http://api.test${path}` && (init?.method ?? 'GET') === method,
    );
  return { fetchMock, calls };
}

async function openLive(path: string) {
  vi.resetModules();
  vi.stubEnv('VITE_USE_API', 'true');
  vi.stubEnv('VITE_API_BASE_URL', 'http://api.test');
  const { App } = await import('../App');
  render(
    <MemoryRouter initialEntries={[path]}>
      <App />
    </MemoryRouter>,
  );
}

const banner = () => within(screen.getByRole('banner'));

const draft = () => ({
  title: '체험 폼',
  note: '',
  settings: { editable: false, cancellable: false, display: { default_mode: 'one_question' } },
  payment_link: null,
  consent_template_id: 'consent_default',
  note_attachments: [],
  sections: [
    {
      section_id: 's1',
      title: '',
      questions: [
        {
          question_id: 'q1',
          template_id: null,
          question_note: '좋아하는 색은?',
          question_type: 'short_answer',
          options: [],
          required: false,
          profile_key: null,
          attachments: [],
          branch_rules: [],
        },
      ],
    },
  ],
  status: 'open',
  share_url: null,
  definition_version: 1,
});

const templates = [{ consent_template_id: 'consent_default', purpose: '목적', retention: '보유' }];

beforeEach(() => {
  window.scrollTo = vi.fn();
  window.sessionStorage.clear();
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
  vi.resetModules();
});

describe('홈 버튼', () => {
  it('스위치가 켜져 있고 비로그인이면 둘러보기 자리가 "로그인 없이 체험"이고 누르면 체험을 시작해 내가 만든 폼으로 간다', async () => {
    const { calls } = stubApi((method, path) => {
      if (path === '/me') return { status: 401 };
      if (method === 'GET' && path === '/trial')
        return { status: 200, body: { enabled: true, active: false } };
      if (method === 'POST' && path === '/trial') return { status: 201, body: { form_id: 'f1' } };
      return undefined;
    });
    const assign = vi.fn();
    vi.stubGlobal('location', { ...window.location, assign });
    await openLive('/');

    fireEvent.click(await screen.findByRole('button', { name: '로그인 없이 체험' }));
    expect(screen.queryByRole('button', { name: '서비스 둘러보기' })).toBeNull();

    await waitFor(() => expect(assign).toHaveBeenCalledWith('/creator'));
    expect(calls('POST', '/trial')).toHaveLength(1);
    // 시작 직후 한 번 띄울 안내를 다음 페이지로 넘긴다.
    expect(window.sessionStorage.getItem('passform.trial-notice')).toBe('1');
  });

  it('스위치가 꺼져 있으면 서비스 둘러보기 그대로다', async () => {
    const { calls } = stubApi((method, path) => {
      if (path === '/me') return { status: 401 };
      if (method === 'GET' && path === '/trial')
        return { status: 200, body: { enabled: false, active: false } };
      return undefined;
    });
    await openLive('/');
    await waitFor(() => expect(calls('GET', '/trial')).toHaveLength(1));
    expect(screen.getByRole('button', { name: '서비스 둘러보기' })).toBeTruthy();
    expect(screen.queryByRole('button', { name: '로그인 없이 체험' })).toBeNull();
  });

  it('Google로 로그인한 사용자에게는 체험 버튼을 보이지 않는다', async () => {
    const { calls } = stubApi((method, path) => {
      if (path === '/me') return { status: 200, body: googleMe };
      if (method === 'GET' && path === '/trial')
        return { status: 200, body: { enabled: true, active: false } };
      return undefined;
    });
    await openLive('/');
    await banner().findByText('가상 사용자');
    await waitFor(() => expect(calls('GET', '/trial')).toHaveLength(1));
    expect(screen.getByRole('button', { name: '서비스 둘러보기' })).toBeTruthy();
  });

  it('시작이 429면 버튼을 다시 누를 수 있고 이동하지 않는다', async () => {
    stubApi((method, path) => {
      if (path === '/me') return { status: 401 };
      if (method === 'GET' && path === '/trial')
        return { status: 200, body: { enabled: true, active: false } };
      if (method === 'POST' && path === '/trial')
        return { status: 429, body: { error: 'too_many_requests' } };
      return undefined;
    });
    const assign = vi.fn();
    vi.stubGlobal('location', { ...window.location, assign });
    await openLive('/');
    fireEvent.click(await screen.findByRole('button', { name: '로그인 없이 체험' }));
    expect(await screen.findByRole('alert')).toBeTruthy();
    expect(assign).not.toHaveBeenCalled();
  });
});

describe('체험 중 머리 줄', () => {
  it('이름 자리에 체험 중만 보이고 삭제 시점은 보이지 않으며, 메뉴는 알림 스위치 없이 "체험 끝내기"로 세션을 끝낸다', async () => {
    const { calls } = stubApi((method, path) => {
      if (path === '/me') return { status: 200, body: trialMe };
      if (method === 'POST' && path === '/me/logout') return { status: 200 };
      if (path === '/me/notifications') return { status: 200, body: [] };
      return { status: 200, body: [] };
    });
    await openLive('/me/forms');
    expect(await banner().findByText('체험 중')).toBeTruthy();
    expect(banner().queryByText('24시간 뒤 삭제')).toBeNull();
    expect(banner().queryByText('체험 사용자')).toBeNull();

    fireEvent.click(banner().getByRole('button', { name: /체험 중/ }));
    expect(screen.queryByRole('switch')).toBeNull();
    expect(screen.queryByRole('button', { name: '로그아웃' })).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: '체험 끝내기' }));
    await waitFor(() => expect(calls('POST', '/me/logout')).toHaveLength(1));
    expect(await banner().findByRole('link', { name: '로그인' })).toBeTruthy();
  });

  it('Google 사용자는 이름과 로그아웃 그대로다', async () => {
    stubApi((_method, path) => {
      if (path === '/me') return { status: 200, body: googleMe };
      return { status: 200, body: [] };
    });
    await openLive('/me/forms');
    expect(await banner().findByText('가상 사용자')).toBeTruthy();
    fireEvent.click(banner().getByRole('button', { name: /가상 사용자/ }));
    expect(screen.getByRole('button', { name: '로그아웃' })).toBeTruthy();
    expect(screen.queryByText('체험 중')).toBeNull();
  });
});

describe('체험 안내', () => {
  const NOTICE_KEY = 'passform.trial-notice';
  const NOTICE_TEXT =
    '체험 중이에요. 마지막으로 사용한 뒤 24시간이 지나면 만든 폼과 응답, 프로필 등 체험 데이터가 모두 지워져요. 오른쪽 위 ‘체험 중’을 눌러 체험을 끝낼 수 있어요. 실제 개인정보는 넣지 마세요.';
  const trialNotice = () =>
    screen.queryAllByRole('alert').find((el) => el.textContent?.includes(NOTICE_TEXT)) ?? null;
  const nav = () => within(screen.getByRole('navigation', { name: '주 메뉴' }));

  it('닫으면 표시를 지우고 다시 열어도 띄우지 않는다', async () => {
    stubApi((_method, path) => {
      if (path === '/me') return { status: 200, body: trialMe };
      return { status: 200, body: [] };
    });
    window.sessionStorage.setItem(NOTICE_KEY, '1');
    await openLive('/creator');
    await waitFor(() => expect(trialNotice()).not.toBeNull());
    expect(window.sessionStorage.getItem(NOTICE_KEY)).toBe('1');
    fireEvent.click(within(trialNotice()!).getByRole('button', { name: '닫기' }));
    expect(trialNotice()).toBeNull();
    expect(window.sessionStorage.getItem(NOTICE_KEY)).toBeNull();

    fireEvent.click(nav().getByRole('link', { name: '내 폼함' }));
    await banner().findByText('체험 중');
    expect(trialNotice()).toBeNull();

    cleanup();
    await openLive('/creator');
    await banner().findByText('체험 중');
    expect(trialNotice()).toBeNull();
  });

  it('닫기 전에는 다른 화면으로 가거나 새로고침해도 남아 있다', async () => {
    stubApi((_method, path) => {
      if (path === '/me') return { status: 200, body: trialMe };
      return { status: 200, body: [] };
    });
    window.sessionStorage.setItem(NOTICE_KEY, '1');
    await openLive('/creator');
    await waitFor(() => expect(trialNotice()).not.toBeNull());

    fireEvent.click(nav().getByRole('link', { name: '내 폼함' }));
    expect(trialNotice()).not.toBeNull();
    fireEvent.click(nav().getByRole('link', { name: '내 프로필' }));
    expect(trialNotice()).not.toBeNull();
    expect(window.sessionStorage.getItem(NOTICE_KEY)).toBe('1');

    // 새로고침: 같은 탭 저장소로 앱을 다시 연다.
    cleanup();
    await openLive('/me/profile');
    await waitFor(() => expect(trialNotice()).not.toBeNull());
  });

  it('체험 끝내기를 누르면 안내가 사라지고 표시를 지운다', async () => {
    const { calls } = stubApi((method, path) => {
      if (path === '/me') return { status: 200, body: trialMe };
      if (method === 'POST' && path === '/me/logout') return { status: 200 };
      return { status: 200, body: [] };
    });
    window.sessionStorage.setItem(NOTICE_KEY, '1');
    await openLive('/creator');
    await waitFor(() => expect(trialNotice()).not.toBeNull());

    fireEvent.click(banner().getByRole('button', { name: /체험 중/ }));
    fireEvent.click(screen.getByRole('button', { name: '체험 끝내기' }));
    await waitFor(() => expect(calls('POST', '/me/logout')).toHaveLength(1));
    await banner().findByRole('link', { name: '로그인' });
    expect(trialNotice()).toBeNull();
    expect(window.sessionStorage.getItem(NOTICE_KEY)).toBeNull();
  });

  it('Google 사용자에게는 표시가 남아 있어도 띄우지 않는다', async () => {
    stubApi((_method, path) => {
      if (path === '/me') return { status: 200, body: googleMe };
      return { status: 200, body: [] };
    });
    window.sessionStorage.setItem(NOTICE_KEY, '1');
    await openLive('/creator');
    await banner().findByText('가상 사용자');
    expect(trialNotice()).toBeNull();
  });
});

describe('체험 중 폼 편집', () => {
  function editHandler(me: unknown): Handler {
    return (method, path) => {
      if (path === '/me') return { status: 200, body: me };
      if (method === 'GET' && path === '/forms/f1/definition')
        return { status: 200, body: draft() };
      if (method === 'GET' && path === '/consent-templates')
        return { status: 200, body: templates };
      return { status: 200, body: [] };
    };
  }

  it('첨부·응답자 파일 칸을 숨기고 공유 링크 자리에 "응답해 보기"를 둔다', async () => {
    stubApi(editHandler(trialMe));
    await openLive('/creator/forms/f1/edit');
    await screen.findByLabelText('질문 1 문구');
    await banner().findByText('체험 중');

    expect(screen.queryByLabelText('폼 설명 파일 첨부')).toBeNull();
    expect(screen.queryByLabelText('질문 1 파일 첨부')).toBeNull();
    expect(screen.queryByText('응답자 파일 첨부 허용')).toBeNull();
    const tryLinks = screen.getAllByRole('link', { name: '응답해 보기' });
    expect(tryLinks.length).toBeGreaterThan(0);
    tryLinks.forEach((link) => expect(link.getAttribute('href')).toBe('/forms/f1'));
    expect(screen.queryByRole('button', { name: 'QR 보기' })).toBeNull();
  });

  it('Google 사용자에게는 첨부 칸이 그대로고 "응답해 보기"가 없다', async () => {
    stubApi(editHandler(googleMe));
    await openLive('/creator/forms/f1/edit');
    await screen.findByLabelText('질문 1 문구');
    await banner().findByText('가상 사용자');

    expect(screen.getByLabelText('폼 설명 파일 첨부')).toBeTruthy();
    expect(screen.getByText('응답자 파일 첨부 허용')).toBeTruthy();
    expect(screen.queryByRole('link', { name: '응답해 보기' })).toBeNull();
  });
});

describe('체험 중 내가 만든 폼', () => {
  it('배포 중인 체험 폼 카드는 "응답해 보기"를 다른 버튼과 같은 줄에, 안내는 공유 링크 줄 자리에 둔다', async () => {
    stubApi((_method, path) => {
      if (path === '/me') return { status: 200, body: trialMe };
      if (path === '/me/created-forms')
        return {
          status: 200,
          body: [
            {
              form_id: 'f1',
              title: '예시 동아리 지원서',
              status: 'open',
              deadline: null,
              share_url: null,
              response_count: 12,
            },
          ],
        };
      return { status: 200, body: [] };
    });
    await openLive('/creator');
    const tryLink = await screen.findByRole('link', { name: '예시 동아리 지원서 응답해 보기' });
    expect(tryLink.getAttribute('href')).toBe('/forms/f1');
    const results = screen.getByRole('button', { name: '예시 동아리 지원서 결과' });
    expect(tryLink.parentElement).toBe(results.parentElement);
    const note = screen.getByText(
      'Google로 로그인하면 실제로 배포해 공유 링크·QR을 만들 수 있어요.',
    );
    expect(note.tagName).toBe('P');
    expect(note.parentElement).not.toBe(results.parentElement);
  });
});

describe('체험 한도 안내 (PR #207 검토)', () => {
  const limit = (reason: string) => new ApiError(409, { error: 'trial_limit_reached', reason });

  it.each([
    ['forms', '체험에서는 폼을 3개까지 만들 수 있어요. 지운 폼도 개수에 들어가요.'],
    ['responses', '체험 폼은 응답을 30건까지 받을 수 있어요.'],
    ['analysis', '오늘 체험에서 쓸 수 있는 AI 분석 횟수를 다 썼어요.'],
    ['saved_form', '체험 중에는 다른 폼을 내 폼함에 담을 수 없어요.'],
    ['uploads', '체험에서는 파일을 올릴 수 없어요.'],
  ])('reason %s는 그 사유의 문구다', (reason, text) => {
    expect(trialLimitMessage(limit(reason))).toBe(text);
  });

  it('체험 한도가 아니거나 모르는 사유면 문구가 없다', () => {
    expect(trialLimitMessage(new ApiError(409, { error: 'form_closed' }))).toBeNull();
    expect(trialLimitMessage(new ApiError(409, { error: 'trial_limit_reached' }))).toBeNull();
    expect(trialLimitMessage(limit('toString'))).toBeNull();
    expect(trialLimitMessage(new ApiError(500, '서버 오류'))).toBeNull();
    expect(trialLimitMessage(new Error('네트워크'))).toBeNull();
  });

  it('공용 오류 문구 함수들이 같은 문구를 쓰고, 체험 한도가 아니면 전과 같다', () => {
    expect(friendlyError(limit('uploads'))).toBe('체험에서는 파일을 올릴 수 없어요.');
    expect(changeErrorText(limit('uploads'))).toBe('체험에서는 파일을 올릴 수 없어요.');
    expect(analyzeErrorMessage(limit('analysis'))).toBe(
      '오늘 체험에서 쓸 수 있는 AI 분석 횟수를 다 썼어요.',
    );
    expect(analyzeErrorMessage(new ApiError(503, { error: 'llm_unavailable' }))).toBe(
      'AI 분석을 지금 쓸 수 없어요. 잠시 뒤 다시 시도해 주세요.',
    );
    expect(analyzeErrorMessage(new ApiError(409, { error: 'other' }))).toBe(
      '분석하지 못했어요. 잠시 뒤 다시 시도해 주세요.',
    );
    expect(analyzeErrorMessage(new Error('네트워크'))).toBe(
      '분석하지 못했어요. 잠시 뒤 다시 시도해 주세요.',
    );
  });

  it.each([
    ['기본', '/creator/forms/new'],
    ['빠른', '/creator/forms/new/quick'],
  ])(
    '%s 모드 새 폼 만들기가 폼 한도에 걸리면 "다시 시도" 없이 사유와 돌아가는 길만 보인다',
    async (_mode, path) => {
      const { calls } = stubApi((method, url) => {
        if (url === '/me') return { status: 200, body: trialMe };
        if (method === 'GET' && url === '/consent-templates')
          return { status: 200, body: templates };
        if (method === 'POST' && url === '/forms')
          return { status: 409, body: { error: 'trial_limit_reached', reason: 'forms' } };
        return { status: 200, body: [] };
      });
      await openLive(path);

      expect(
        await screen.findByText(
          '체험에서는 폼을 3개까지 만들 수 있어요. 지운 폼도 개수에 들어가요.',
        ),
      ).toBeTruthy();
      expect(screen.queryByText('새 폼을 만들지 못했어요.')).toBeNull();
      expect(screen.queryByRole('button', { name: '다시 시도' })).toBeNull();
      expect(screen.queryByText(/trial_limit_reached|forms/)).toBeNull();
      expect(calls('POST', '/forms')).toHaveLength(1);

      fireEvent.click(screen.getByRole('button', { name: '내가 만든 폼으로 돌아가기' }));
      await waitFor(() => expect(calls('GET', '/me/created-forms')).toHaveLength(1));
      expect(calls('POST', '/forms')).toHaveLength(1);
    },
  );

  it('폼 복제가 폼 한도에 걸리면 그 카드 아래에 사유를 보인다', async () => {
    stubApi((method, url) => {
      if (url === '/me') return { status: 200, body: trialMe };
      if (url === '/me/created-forms')
        return {
          status: 200,
          body: [
            {
              form_id: 'f1',
              title: '예시 동아리 지원서',
              status: 'open',
              deadline: null,
              share_url: null,
              response_count: 12,
            },
          ],
        };
      if (method === 'POST' && url === '/forms/f1/copy')
        return { status: 409, body: { error: 'trial_limit_reached', reason: 'forms' } };
      return { status: 200, body: [] };
    });
    await openLive('/creator');
    fireEvent.click(await screen.findByRole('button', { name: '예시 동아리 지원서 복제' }));
    expect((await screen.findByRole('alert')).textContent).toBe(
      '체험에서는 폼을 3개까지 만들 수 있어요. 지운 폼도 개수에 들어가요.',
    );
  });

  it('분석이 체험 한도에 걸리면 사유를 보이고 일시적 오류 문구는 보이지 않는다', async () => {
    const definition: CreatorFormDefinition = {
      ...(draft() as unknown as CreatorFormDefinition),
      settings: {
        editable: false,
        cancellable: false,
        display: { default_mode: 'one_question' },
        ai_summary: { enabled: true },
      },
    };
    const analyze = vi.fn(() => Promise.reject(limit('analysis')));
    render(
      <ExplorePage
        definition={definition}
        results={{ response_count: 12, combined: { questions: [] }, versions: [] }}
        analyze={analyze}
        loadResponse={() => Promise.reject(new Error('부르지 않는다'))}
        onBuilder={() => {}}
        renderDashboard={({ aiResult, aside }) => (
          <>
            {aiResult}
            {aside}
          </>
        )}
      />,
    );
    fireEvent.change(screen.getByLabelText('응답에 대해 묻기'), {
      target: { value: '지원자는 몇 명이야?' },
    });
    fireEvent.click(screen.getByRole('button', { name: '질문 보내기' }));

    expect(
      await screen.findByText('오늘 체험에서 쓸 수 있는 AI 분석 횟수를 다 썼어요.'),
    ).toBeTruthy();
    expect(screen.queryByText('분석하지 못했어요. 잠시 뒤 다시 시도해 주세요.')).toBeNull();
    expect(analyze).toHaveBeenCalledTimes(1);
  });
});

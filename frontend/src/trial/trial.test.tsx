// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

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
  it('이름 자리에 체험 중과 삭제 시점을 보이고, 메뉴는 알림 스위치 없이 "체험 끝내기"로 세션을 끝낸다', async () => {
    const { calls } = stubApi((method, path) => {
      if (path === '/me') return { status: 200, body: trialMe };
      if (method === 'POST' && path === '/me/logout') return { status: 200 };
      if (path === '/me/notifications') return { status: 200, body: [] };
      return { status: 200, body: [] };
    });
    await openLive('/me/forms');
    expect(await banner().findByText('체험 중')).toBeTruthy();
    expect(banner().getByText('24시간 뒤 삭제')).toBeTruthy();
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

describe('체험 시작 직후 안내', () => {
  it('한 번만 띄우고 다시 열면 띄우지 않는다', async () => {
    stubApi((_method, path) => {
      if (path === '/me') return { status: 200, body: trialMe };
      return { status: 200, body: [] };
    });
    window.sessionStorage.setItem('passform.trial-notice', '1');
    await openLive('/creator');
    expect(screen.getByRole('alert').textContent).toContain('실제 개인정보를 넣지 마세요.');
    expect(window.sessionStorage.getItem('passform.trial-notice')).toBeNull();
    fireEvent.click(within(screen.getByRole('alert')).getByRole('button', { name: '닫기' }));
    expect(screen.queryByText('실제 개인정보를 넣지 마세요.')).toBeNull();

    cleanup();
    await openLive('/creator');
    await banner().findByText('체험 중');
    expect(screen.queryByText('실제 개인정보를 넣지 마세요.')).toBeNull();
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

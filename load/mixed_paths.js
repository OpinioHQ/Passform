// AC34 — 동시 사용자 300명이 10분 동안 폼 조회·제출·내 폼함·자동채우기를 섞어 요청한다(SPEC AC34, analyze 제외).
// 측정 조건(사용자 수·시간·비율·폼 수)은 사람이 측정 전에 정했다. 결과를 보고 바꾸지 않는다(load/README.md).
// 대상은 로컬 서버뿐이다. 운영 서버에는 실행하지 않는다.
// 실행: docker run --rm -v "${PWD}\load:/load" grafana/k6:1.0.0 run -e BASE_URL=http://host.docker.internal:8081 \
//         --summary-export /load/summary_ac34.json --out csv=/load/run_ac34.csv /load/mixed_paths.js
// 짧은 시험: -e SMOKE=1 (VU 5명, 30초, 체험 세션 5개).
// 전제: 서버에 load/fixture_ac34.sql을 넣었고 로그인 없는 체험(GUEST_TRIAL_ENABLED=true)이 켜져 있다.
// 로그인 경로(내 폼함·자동채우기)는 체험 세션(POST /trial)으로 잰다. Google 로그인은 자동화할 수 없다.
import http from 'k6/http';
import { check, sleep, fail } from 'k6';
import { Counter } from 'k6/metrics';

const BASE_URL = __ENV.BASE_URL || 'http://host.docker.internal:8081';
const SLUGS = ['loadtest-ac34-1', 'loadtest-ac34-2', 'loadtest-ac34-3', 'loadtest-ac34-4', 'loadtest-ac34-5'];
const SMOKE = Boolean(__ENV.SMOKE);
const USERS = SMOKE ? 5 : 300;
// 제출 답의 "이름"(input_format name) 칸에 넣는 고정 문자열.
const NAME_ANSWER = '부하시험';

if (!/^http:\/\/(localhost|127\.0\.0\.1|host\.docker\.internal)(:\d+)?$/.test(BASE_URL)) {
  throw new Error(`로컬 주소만 허용한다: ${BASE_URL}`);
}

// AC34: 실패는 5xx와 타임아웃이다. 4xx는 실패로 세지 않고 따로 센다(0이어야 정상).
http.setResponseCallback(http.expectedStatuses({ min: 200, max: 499 }));

const client4xx = new Counter('client_4xx');

const scenario = SMOKE
  ? { executor: 'constant-vus', vus: USERS, duration: '30s' }
  : {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: '1m', target: USERS },
        { duration: '10m', target: USERS },
        { duration: '30s', target: 0 },
      ],
    };

// 목표값은 SPEC AC34 그대로다(성공률 99% 이상, p95 2초 이하). 바꾸지 않는다.
// 판정은 본 요청(phase:measure)만 본다. 준비 요청(endpoint:setup, phase:setup)은 뺀다.
const ENDPOINTS = ['view', 'submit', 'inbox', 'autofill'];
const thresholds = {
  'http_req_failed{phase:measure}': ['rate<0.01'],
  'http_req_duration{phase:measure}': ['p(95)<2000'],
  'client_4xx{phase:measure}': ['count>=0'],
};
for (const endpoint of ENDPOINTS) {
  thresholds[`http_req_failed{endpoint:${endpoint}}`] = ['rate<0.01'];
  thresholds[`http_req_duration{endpoint:${endpoint}}`] = ['p(95)<2000'];
  thresholds[`client_4xx{endpoint:${endpoint}}`] = ['count>=0'];
}

export const options = {
  scenarios: { mixed_paths: scenario },
  thresholds,
  setupTimeout: '10m',
  summaryTrendStats: ['avg', 'min', 'med', 'max', 'p(90)', 'p(95)', 'p(99)', 'count'],
};

function pick(list) {
  return list[Math.floor(Math.random() * list.length)];
}

function count4xx(res, endpoint) {
  if (res.status >= 400 && res.status < 500) {
    client4xx.add(1, { endpoint, phase: 'measure', status: String(res.status) });
  }
}

function cookieOf(jar, name) {
  const values = jar.cookiesForURL(`${BASE_URL}/`)[name];
  return values && values.length > 0 ? values[0] : null;
}

function setupParams(jar, extra) {
  return Object.assign({ jar, tags: { endpoint: 'setup', phase: 'setup' } }, extra || {});
}

function requireStatus(res, status, what) {
  if (res.status !== status) {
    fail(`${what}: ${status}이 아니라 ${res.status}`);
  }
}

// 준비: 폼 5개의 정의를 읽고, 비로그인 제출용 XSRF 쿠키와 체험 세션 USERS개를 차례로 만든다.
// 돌려주는 값에는 세션 쿠키·XSRF 토큰이 들어 있다. --summary-export가 이 값을 setup_data로 담으므로 커밋 전에 지운다(load/README.md "실행" 5).
export function setup() {
  const anonJar = new http.CookieJar();
  const forms = SLUGS.map((slug) => {
    const res = http.get(`${BASE_URL}/f/${slug}`, setupParams(anonJar));
    requireStatus(res, 200, `폼 조회 ${slug}`);
    const form = res.json();
    const questions = [];
    for (const section of form.sections) {
      for (const q of section.questions) {
        questions.push({
          question_id: q.question_id,
          question_type: q.question_type,
          options: q.options || [],
          required: q.required,
          input_kind: q.input_format ? q.input_format.kind : null,
        });
      }
    }
    return { slug, form_id: form.form_id, definition_version: form.definition_version, questions };
  });
  const anonXsrf = cookieOf(anonJar, 'XSRF-TOKEN');
  if (!anonXsrf) {
    fail('비로그인 XSRF-TOKEN 쿠키를 받지 못했다');
  }

  const sessions = [];
  for (let i = 0; i < USERS; i++) {
    const jar = new http.CookieJar();
    const status = http.get(`${BASE_URL}/trial`, setupParams(jar));
    requireStatus(status, 200, 'GET /trial');
    if (status.json().enabled !== true) {
      fail('로그인 없는 체험이 꺼져 있다(GUEST_TRIAL_ENABLED=true 필요)');
    }
    const token = cookieOf(jar, 'XSRF-TOKEN');
    if (!token) {
      fail('GET /trial 뒤 XSRF-TOKEN 쿠키가 없다');
    }
    const start = http.post(`${BASE_URL}/trial`, null,
      setupParams(jar, { headers: { 'X-XSRF-TOKEN': decodeURIComponent(token) } }));
    requireStatus(start, 201, 'POST /trial');
    const profiles = http.get(`${BASE_URL}/me/profiles`, setupParams(jar));
    requireStatus(profiles, 200, 'GET /me/profiles');
    const list = profiles.json();
    if (!Array.isArray(list) || list.length === 0) {
      fail('체험 사용자의 프로필이 없다');
    }
    sessions.push({ cookies: jar.cookiesForURL(`${BASE_URL}/`), profile_id: list[0].profile_id });
  }
  return { forms, anonXsrf, sessions };
}

// 가상 사용자마다 비로그인 쿠키 상자(조회·제출)와 자기 체험 세션의 쿠키 상자(내 폼함·자동채우기)를 따로 둔다.
let anonJar = null;
let authJar = null;
let session = null;

function prepare(data) {
  if (anonJar) {
    return;
  }
  anonJar = new http.CookieJar();
  anonJar.set(BASE_URL, 'XSRF-TOKEN', data.anonXsrf, { path: '/' });
  session = data.sessions[(__VU - 1) % data.sessions.length];
  authJar = new http.CookieJar();
  for (const [name, values] of Object.entries(session.cookies)) {
    authJar.set(BASE_URL, name, values[0], { path: '/' });
  }
}

function tags(endpoint) {
  return { endpoint, phase: 'measure' };
}

function view(data) {
  const form = pick(data.forms);
  const res = http.get(`${BASE_URL}/f/${form.slug}`, { jar: anonJar, tags: tags('view') });
  count4xx(res, 'view');
  check(res, { 'view 200': (r) => r.status === 200 });
}

function answersFor(form) {
  const answers = [];
  for (const q of form.questions) {
    if (q.question_type === 'checkbox') {
      answers.push({ question_id: q.question_id, value: [pick(q.options)] });
    } else if (q.options.length > 0) {
      answers.push({ question_id: q.question_id, value: pick(q.options) });
    } else if (q.input_kind === 'name') {
      answers.push({ question_id: q.question_id, value: NAME_ANSWER });
    } else if (q.required) {
      fail(`이 스크립트가 채우지 못하는 필수 문항: ${q.question_id}`);
    }
  }
  return answers;
}

// 비로그인 제출. 화면과 같게 쿠키의 XSRF-TOKEN을 X-XSRF-TOKEN 헤더로 보낸다(frontend/src/api/client.ts).
function submit(data) {
  const form = pick(data.forms);
  const token = cookieOf(anonJar, 'XSRF-TOKEN') || data.anonXsrf;
  const body = JSON.stringify({ form_version: form.definition_version, answers: answersFor(form), consent_agreed: true });
  const res = http.post(`${BASE_URL}/forms/${form.form_id}/responses`, body, {
    jar: anonJar,
    headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': decodeURIComponent(token) },
    tags: tags('submit'),
  });
  count4xx(res, 'submit');
  check(res, { 'submit 201': (r) => r.status === 201 });
}

function inbox() {
  const res = http.get(`${BASE_URL}/me/forms`, { jar: authJar, tags: tags('inbox') });
  count4xx(res, 'inbox');
  check(res, { 'inbox 200': (r) => r.status === 200 });
}

function autofill(data) {
  const form = pick(data.forms);
  const token = cookieOf(authJar, 'XSRF-TOKEN');
  const res = http.post(`${BASE_URL}/forms/${form.form_id}/autofill`, JSON.stringify({ profile_id: session.profile_id }), {
    jar: authJar,
    headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': token ? decodeURIComponent(token) : '' },
    tags: tags('autofill'),
  });
  count4xx(res, 'autofill');
  check(res, {
    'autofill 200': (r) => r.status === 200,
    'autofill 이름 채움': (r) => r.status === 200 && r.json().answers.some((a) => a.question_id === 'q3' && a.value),
  });
}

// 반복마다 비율대로 하나를 고르고 1~3초 쉰다: 폼 조회 40% / 제출 20% / 내 폼함 25% / 자동채우기 15%.
export default function (data) {
  prepare(data);
  const roll = Math.random();
  if (roll < 0.4) {
    view(data);
  } else if (roll < 0.6) {
    submit(data);
  } else if (roll < 0.85) {
    inbox();
  } else {
    autofill(data);
  }
  sleep(1 + Math.random() * 2);
}

// AC34 일부 — 로그인 없이 되는 경로(폼 조회 GET /f/{slug}, 비로그인 제출 POST /forms/{form_id}/responses)만 잰다.
// 대상은 로컬 서버뿐이다. 운영 서버에는 실행하지 않는다.
// 실행: docker run --rm -v "${PWD}\load:/load" grafana/k6:1.0.0 run -e BASE_URL=http://host.docker.internal:8080 \
//         --summary-export /load/summary.json /load/public_paths.js
// 짧은 시험: -e SMOKE=1 (VU 5명, 30초). 조회만: -e MODE=view
import http from 'k6/http';
import { check, sleep, fail } from 'k6';
import { Counter } from 'k6/metrics';

const BASE_URL = __ENV.BASE_URL || 'http://host.docker.internal:8080';
const SLUG = __ENV.SLUG || 'loadtest-public';
const MODE = __ENV.MODE || 'view_submit';

if (!/^http:\/\/(localhost|127\.0\.0\.1|host\.docker\.internal)(:\d+)?$/.test(BASE_URL)) {
  throw new Error(`로컬 주소만 허용한다: ${BASE_URL}`);
}

// AC34: 실패는 5xx와 타임아웃이다. 4xx는 실패로 세지 않고 따로 센다(0이어야 정상).
http.setResponseCallback(http.expectedStatuses({ min: 200, max: 499 }));

const client4xx = new Counter('client_4xx');

const scenario = __ENV.SMOKE
  ? { executor: 'constant-vus', vus: 5, duration: '30s' }
  : {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: '1m', target: 300 },
        { duration: '10m', target: 300 },
        { duration: '30s', target: 0 },
      ],
    };

// 목표값은 SPEC AC34 그대로다(성공률 99% 이상, p95 2초 이하). 바꾸지 않는다.
const thresholds = {
  http_req_failed: ['rate<0.01'],
  http_req_duration: ['p(95)<2000'],
  'http_req_failed{endpoint:view}': ['rate<0.01'],
  'http_req_duration{endpoint:view}': ['p(95)<2000'],
  'client_4xx{endpoint:view}': ['count>=0'],
};
if (MODE !== 'view') {
  thresholds['http_req_failed{endpoint:submit}'] = ['rate<0.01'];
  thresholds['http_req_duration{endpoint:submit}'] = ['p(95)<2000'];
  thresholds['client_4xx{endpoint:submit}'] = ['count>=0'];
}

export const options = {
  scenarios: { public_paths: scenario },
  thresholds,
  summaryTrendStats: ['avg', 'min', 'med', 'max', 'p(90)', 'p(95)', 'p(99)', 'count'],
};

function pick(list) {
  return list[Math.floor(Math.random() * list.length)];
}

function count4xx(res, endpoint) {
  if (res.status >= 400 && res.status < 500) {
    client4xx.add(1, { endpoint, status: String(res.status) });
  }
}

export default function () {
  const view = http.get(`${BASE_URL}/f/${SLUG}`, { tags: { endpoint: 'view' } });
  count4xx(view, 'view');
  const viewOk = check(view, { 'view 200': (r) => r.status === 200 });
  if (!viewOk || MODE === 'view') {
    sleep(1 + Math.random() * 2);
    return;
  }

  const form = view.json();
  // 필수 문항을 모두 채운 유효한 답. 선택형만 있는 폼(form_a 버전 1)을 전제한다.
  const answers = [];
  for (const section of form.sections) {
    for (const q of section.questions) {
      if (q.question_type === 'checkbox') {
        answers.push({ question_id: q.question_id, value: [pick(q.options)] });
      } else if (q.options && q.options.length > 0) {
        answers.push({ question_id: q.question_id, value: pick(q.options) });
      } else if (q.required) {
        fail(`선택지 없는 필수 문항은 이 스크립트가 다루지 않는다: ${q.question_id}`);
      }
    }
  }

  // 화면과 같게 응답 쿠키의 XSRF-TOKEN을 X-XSRF-TOKEN 헤더로 보낸다(frontend/src/api/client.ts).
  const jar = http.cookieJar().cookiesForURL(`${BASE_URL}/`);
  const token = jar['XSRF-TOKEN'] && jar['XSRF-TOKEN'][0];
  if (!token) {
    fail('XSRF-TOKEN 쿠키가 없다');
  }

  const body = JSON.stringify({
    form_version: form.definition_version,
    answers,
    consent_agreed: true,
  });
  const submit = http.post(`${BASE_URL}/forms/${form.form_id}/responses`, body, {
    headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': decodeURIComponent(token) },
    tags: { endpoint: 'submit' },
  });
  count4xx(submit, 'submit');
  check(submit, { 'submit 201': (r) => r.status === 201 });

  sleep(1 + Math.random() * 2);
}

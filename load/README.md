# load/ — AC34 부하 시험

`docs/SPEC.md` AC34(592~593행): 동시 사용자 300명이 10분 동안 요청할 때 요청 성공률 99% 이상, p95 응답시간 2초 이하. 실패는 5xx와 타임아웃이다. 대상은 폼 조회·자동채우기·제출·내 폼함이고 `analyze`는 뺀다.

| 파일 | 내용 |
|---|---|
| `mixed_paths.js` | AC34 정의대로 네 끝점을 섞어 재는 k6 스크립트(이번 측정) |
| `fixture_ac34.sql` | 제작자 5명·배포된 폼 5개(`loadtest-ac34-1`~`5`) |
| `summary_ac34.json` | 이번 측정의 k6 `--summary-export` 결과(`setup_data`는 지움, 아래 "실행") |
| `public_paths.js`, `fixture.sql`, `summary_d.json` | 지난 측정(PR #185 run D) — 로그인 없는 경로만, 폼 1개에 300명이 몰리는 최악 상황. 근거로 남기며 내용은 고치지 않았다 |

목표값(성공률 99%·p95 2초)은 SPEC 값 그대로이며 사람이 승인해야 바꾼다(AGENTS.md 4절).

## 측정 조건 (사람이 측정 전에 정함)

SPEC은 끝점 비율과 폼 수를 정하지 않는다. 아래 값은 사람이 측정 전에 정했고, 결과를 본 뒤 바꾸지 않았다.

- 300명. 1분 동안 300명까지 올리고 → 10분 유지 → 30초 동안 내린다.
- 반복마다 아래 비율로 요청 하나를 고르고 1~3초 쉰다: 폼 조회 40% / 제출 20% / 내 폼함 25% / 자동채우기 15%.
- 폼 5개를 제작자 5명이 하나씩 가진다. 제출은 제작자별로 줄을 서므로 제작자를 나눴다. 조회·제출·자동채우기는 5개 중 무작위로 고른다.
- 끝점
  - 폼 조회: `GET /f/{slug}`(비로그인)
  - 제출: 비로그인 `POST /forms/{form_id}/responses`, `X-XSRF-TOKEN` 헤더. 필수 문항을 모두 채운다(선택형은 무작위, "이름"은 고정 문자열).
  - 내 폼함: 로그인 `GET /me/forms`
  - 자동채우기: 로그인 `POST /forms/{form_id}/autofill {profile_id}`
- **로그인 경로는 체험 세션으로 측정했다.** Google 로그인은 자동화할 수 없고 인증 우회 코드는 쓰지 않는다. `setup()`이 로그인 없는 체험(SPEC 4절)을 켠 로컬 서버에서 `POST /trial`로 체험 세션 300개를 차례로 만들고, 가상 사용자마다 자기 세션 하나를 쓴다. 체험 사용자는 프로필 1개와 내 폼함 4건을 미리 가진다.
- 판정에서는 준비 요청(`endpoint:setup`, `phase:setup`)을 뺀다. 판정 대상은 본 요청(`phase:measure`)이다. 4xx는 실패로 세지 않고 `client_4xx`로 따로 센다(0이어야 정상).

## 실행

로컬 서버에만 쓴다. 스크립트는 `localhost`·`127.0.0.1`·`host.docker.internal`이 아닌 주소를 거부한다. 운영 서버에는 실행하지 않는다.

1. 빈 DB를 하나 만들고, 그 DB를 가리키는 `.env`로 서버를 띄운다(`./gradlew bootRun`, Flyway가 스키마를 만든다). 이번 측정에 쓴 값은 다음과 같다(DB 계정 값은 생략).

   ```
   DB_PORT=5433
   DB_NAME=passform_load_ac34
   SERVER_PORT=8081
   SESSION_COOKIE_SECURE=false
   GUEST_TRIAL_ENABLED=true
   GUEST_TRIAL_START_PER_MINUTE=100000
   GUEST_TRIAL_START_PER_DAY=100000
   SUBMISSION_RATE_PER_FORM=1000000
   SUBMISSION_RATE_PER_ADDRESS=1000000
   TRACE_ENABLED=false
   ```

   - k6는 IP 하나에서 요청한다. 그래서 남용 방지 한도(체험 시작 같은 IP 1분 5회·하루 20회, 제출 같은 IP·폼 1분 60건·IP 1분 300건)를 **이 로컬 서버에서만** 올린다.
   - `SERVER_PORT`는 `.env`(properties 파일)에 적어서는 `server.port`로 연결되지 않을 수 있다. 이번에는 bootRun을 띄우는 셸의 환경변수로도 줬다.
   - OpenAI 키는 필요 없다.
2. fixture를 넣는다: `docker exec -i <DB 컨테이너> psql -U passform -d passform_load_ac34 -v ON_ERROR_STOP=1 < load/fixture_ac34.sql`
3. 짧은 시험(5명·30초·체험 세션 5개). 4xx 0이고 네 끝점이 모두 성공해야 본 측정으로 간다.

   ```
   docker run --rm -v "${PWD}\load:/load" grafana/k6:1.0.0 run -e SMOKE=1 -e BASE_URL=http://host.docker.internal:8081 /load/mixed_paths.js
   ```

4. 본 측정:

   ```
   docker run --rm -v "${PWD}\load:/load" grafana/k6:1.0.0 run -e BASE_URL=http://host.docker.internal:8081 --summary-export /load/summary_ac34.json --out csv=/load/run_ac34.csv /load/mixed_paths.js
   ```

5. **커밋하기 전에 summary에서 `setup_data`를 지운다.** k6의 `--summary-export`는 `setup()`이 돌려준 값을 그대로 담는다. 여기에는 체험 세션 쿠키와 XSRF 토큰이 들어 있다.

   ```
   python -I -c "import json; p='load/summary_ac34.json'; d=json.load(open(p, encoding='utf-8')); d.pop('setup_data', None); open(p, 'w', encoding='utf-8', newline='\n').write(json.dumps(d, ensure_ascii=False, indent=4) + '\n')"
   ```

   요청 단위 CSV(`run_*.csv`, 이번에는 약 230MB)는 커밋하지 않는다.

## 결과 — 2026-12-08, main 4cb971e, 로컬

판정: **통과.** 네 끝점과 전체 모두 성공률 100%(목표 99% 이상), p95 0.23초 이하(목표 2초 이하)였다. 5xx·타임아웃·4xx는 모두 0건이다.

| 끝점 | 요청 수 | 성공률 | 4xx | p50 | p95 | p99 | 최대 |
|---|---|---|---|---|---|---|---|
| 폼 조회 | 38,238 | 100% | 0 | 0.011초 | 0.064초 | 0.197초 | 1.61초 |
| 제출 | 19,047 | 100% | 0 | 0.033초 | 0.230초 | 0.770초 | 2.64초 |
| 내 폼함 | 23,730 | 100% | 0 | 0.019초 | 0.098초 | 0.291초 | 1.76초 |
| 자동채우기 | 14,208 | 100% | 0 | 0.013초 | 0.073초 | 0.248초 | 2.36초 |
| **전체(네 끝점 합)** | **95,223** | **100%** | **0** | **0.016초** | **0.111초** | **0.370초** | **2.64초** |

- 처리량: 측정 구간 690초 동안 138.0 요청/초. 준비 요청 905건은 빠졌다(체험 세션 300개 × 3 + 폼 5개). 준비에는 약 2분이 걸렸다.
- 실제 비율: 조회 40.2% / 제출 20.0% / 내 폼함 24.9% / 자동채우기 14.9%.
- 체크 109,431건이 모두 통과했다. 자동채우기는 매번 "이름" 문항 값을 돌려줬다.
- 1분 단위 전체 p95
  - 0~2분째 0.03~0.06초, 3분째 0.39초, 4~10분째 0.09~0.16초. 같은 구간의 제출 p95는 0.16~0.40초였다.
  - 3분째의 오름은 5초 동안(13:52:09 무렵, 그 5초의 p95 1.58초·최대 2.64초)만 있었다. 원인은 확인하지 못했다. 서버 로그에 WARN·ERROR는 없었다.
  - 그 약 45초 전에 마감 알림 스케줄러가 사이트 알림 306건을 만들었다. 체험 사용자의 작성 중 폼이 마감 20시간 뒤이기 때문이다.
- DB 연결(`pg_stat_activity`, 이 DB만)
  - 3분 무렵: idle 8, idle in transaction 2(ClientRead), active 0
  - 7분 무렵: idle 10(ClientRead)
  - 잠금 대기는 없었다.

## 한계

- 로컬 PC 한 대에서 서버·DB(Docker)·k6(Docker)가 함께 돌았다. 운영 환경(AWS)의 결과가 아니다.
- 로그인 경로(내 폼함·자동채우기)는 Google 로그인 세션이 아니라 체험 세션으로 쟀다. 서버의 처리 경로는 같다. 다만 체험 세션은 요청마다 두 가지를 더 거친다. 체험 사용자가 있는지 DB에서 확인하고, 활동을 기록한다(`last_active_at`은 사용자마다 5분에 한 번 DB에 쓴다).
- 남용 방지 한도(체험 시작·제출 횟수)는 IP 하나에서 요청하는 측정을 위해 이 로컬 서버에서만 올렸다. 운영 한도로는 같은 IP에서 이만큼 요청할 수 없다.
- 끝점 비율과 폼 수(5개, 제작자 5명)는 SPEC에 없다. 사람이 측정 전에 정했다. 비율이나 폼 수가 다르면 결과가 달라질 수 있다.
- 한 번만 쟀다.

## 지난 측정과 다른 점 — 폼 1개 최악 상황

`public_paths.js`(PR #185 run D, 2026-11-29)는 로그인 없는 경로(조회 → 제출)만 쟀고, 300명 전원이 폼 1개(제작자 1명)에 제출했다. 그때 제출 p95는 10.10초, 조회 p95는 1.44초로 목표를 넘었다(`summary_d.json`).

같은 제작자의 제출은 서버가 차례로 처리한다. 그래서 한 제작자의 폼에 제출이 몰리는 상황은 이번 측정으로 나아진 것이 아니다. 이번 측정은 제출이 제작자 5명에게 나뉘고(제작자당 초당 약 5.5건, 지난 측정의 한 폼은 초당 약 35건), 요청의 80%가 제출이 아닌 경우다. 두 결과는 서로 다른 상황을 잰 것이라 함께 남긴다.

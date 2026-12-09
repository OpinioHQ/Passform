# 배포 절차 (이슈 #47)

사람이 서버와 콘솔에서 하는 일을 순서대로 적는다. 결정과 이유는 `docs/ARCHITECTURE.md` 10절.
로컬 개발(`localhost:5173` + `8080`, 루트 `docker-compose.yml`)은 이 폴더와 무관하다.

| 구성 | 위치 |
|---|---|
| 프론트 | `https://app.passform.kr` — Vercel, 루트 디렉터리 `frontend/` |
| 백엔드 | `https://api.passform.kr` — EC2 한 대, `deploy/compose.yml`(app, db, caddy) |

## 1. EC2 준비 (한 번)

1. 루트 볼륨은 20GB 이상으로 만든다(이 서버는 30GB gp3). Ubuntu AMI 기본 8GB면 스왑, 이미지, DB, 백업으로 디스크가 차서 Postgres 쓰기와 백업이 함께 실패한다.
2. 보안 그룹 인바운드는 22(내 IP만), 80, 443(TCP·UDP)만 연다. 5432는 열지 않는다.
3. DNS `api.passform.kr` A 레코드가 이 서버의 고정 IP를 가리키는지 확인한다(Caddy 인증서 발급 조건).
4. Docker와 스왑(t3.small에서 이미지 빌드 중 메모리 부족 방지)을 준비한다.

   ```sh
   sudo apt-get update && sudo apt-get install -y docker.io docker-compose-v2 git
   sudo usermod -aG docker "$USER"   # 다시 로그인
   sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile && sudo mkswap /swapfile && sudo swapon /swapfile
   echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
   ```

## 2. 비밀값 (서버에서만)

```sh
git clone https://github.com/OpinioHQ/Passform.git && cd Passform/deploy
cp .env.example .env && chmod 600 .env
vi .env   # change-me를 모두 실제 값으로 바꾼다
```

- `.env`는 `.gitignore` 대상이다. 값을 화면 공유, 메신저, 이슈, PR에 붙이지 않는다.
- `docker compose config`는 값을 그대로 출력하므로 그 출력을 공유하지 않는다.
- 마감 알림 메일: 보내는 Gmail 계정에서 2단계 인증을 켜고 앱 비밀번호를 만든 뒤, 서버의 `.env`에서 `MAIL_USERNAME`(그 Gmail 주소)과 `MAIL_PASSWORD`(앱 비밀번호)를 채우고 `docker compose up -d`로 다시 띄운다. 비워 두면 메일 없이 사이트 알림만 만든다.

## 3. 백엔드 띄우기

```sh
cd ~/Passform/deploy
docker compose up -d --build
docker compose ps
curl -s https://api.passform.kr/health   # {"status":"ok"}
```

첫 빌드는 몇 분 걸린다. Flyway가 첫 실행에서 스키마를 만든다.

## 4. 프론트 (Vercel)

- Root Directory `frontend`, Framework Vite, Build `npm run build`, Output `dist`.
- API 주소는 `frontend/.env.production`에 있다. Vercel에 `VITE_USE_API`·`VITE_API_BASE_URL`을 넣었다면 `.env.production`과 같은 값이어야 한다(Vercel 값이 우선한다). 그 밖의 값은 Vercel에 넣지 않는다.
- 새로고침 라우팅은 `frontend/vercel.json`이 처리한다.

## 5. 첫날 확인 (이슈 #47 완료 조건)

1. `https://api.passform.kr/health`가 200과 `{"status":"ok"}`.
2. `https://app.passform.kr`에서 Google 로그인 → 다시 `app.passform.kr`로 돌아와 내 이름이 보인다.
3. 개발자 도구 쿠키: `JSESSIONID`(api.passform.kr, Secure, HttpOnly, SameSite=Lax), `XSRF-TOKEN`(passform.kr, Secure, SameSite=Lax).
4. 로그인 없이 공유 링크로 응답 제출이 된다(CSRF 확인).
5. Google 테스트 사용자로 등록하지 않은 계정으로도 로그인되는지 본다(ARCHITECTURE 10절).
6. 저장소, Vercel 환경변수, `VITE_` 값 어디에도 비밀값이 없다.

## 6. 첫 폼 배포 전 확인

1. OpenAI 프로젝트의 데이터 설정(Residency, 데이터 공유 꺼짐)이 SPEC 222행의 AI 요약 고지(처리 국가 "OpenAI가 정하는 국외 지역…")와 같은지 확인한다.
2. 다르면 폼을 배포하기 전에 고지를 먼저 고친다(SPEC 374행). 고지는 폼을 처음 배포할 때 그 폼에 고정되어 나중에 바뀌지 않는다(SPEC 168행).

## 7. 업데이트와 운영

```sh
cd ~/Passform && git pull
cd deploy && GIT_COMMIT=$(git rev-parse --short HEAD) docker compose up -d --build app
docker compose logs --tail 100 app
docker image prune -f   # 이전 빌드가 남긴 이름 없는 이미지를 지운다
```

- `GIT_COMMIT`은 추적 기록의 `versions.commit`이 된다. 빼고 빌드하면 `unknown`으로 남는다.
- `Caddyfile`이 바뀐 업데이트(예: 요청 본문 한도)는 Caddy도 다시 띄운다. 먼저 새 파일을 검사하고, 파일 하나를 연결해 둔 컨테이너라 `reload`가 아니라 새로 만든다. 다시 띄우는 동안 몇 초 접속이 끊긴다.

  ```sh
  cd ~/Passform/deploy
  docker run --rm -v "$PWD/Caddyfile:/etc/caddy/Caddyfile:ro" caddy:2 caddy validate --config /etc/caddy/Caddyfile
  docker compose up -d --force-recreate caddy
  docker compose logs --tail 50 caddy
  ```

- 제출 횟수 제한(1분 기준)은 app 메모리에 있어 app을 다시 띄우면 기록이 사라진다. 값을 바꿀 때는 `.env`에 `SUBMISSION_RATE_PER_FORM`(기본 60), `SUBMISSION_RATE_PER_ADDRESS`(기본 300), `SUBMISSION_RATE_WINDOW`(기본 `PT1M`), `SUBMISSION_RATE_MAX_CELLS`(기본 100000), `UPLOAD_MAX_IN_FLIGHT_BYTES`(기본 5000000000)를 넣고 `docker compose up -d app`으로 app만 다시 띄운다. 같은 망에서 여러 사람이 한꺼번에 제출해 429가 나면 `SUBMISSION_RATE_PER_FORM`부터 올린다.
- 추적 기록(AI 결과 탐색 요청마다 한 줄, README "추적 기록"): `.env`에 `TRACE_ENABLED=true`와 `TRACE_PSEUDONYM_KEY`(`openssl rand -hex 32`로 만든 값)를 넣고 `docker compose up -d app`으로 다시 띄운다. 파일은 볼륨 `trace_data` 안의 `/app/logs/trace.jsonl`에만 있고 저장소에 올리지 않는다. 열람은 팀 두 사람만 한다.
  - 보기: `docker compose exec app tail -n 5 /app/logs/trace.jsonl`
  - 서버 안에서 집계용으로 꺼내기: `docker compose cp app:/app/logs/trace.jsonl ~/trace-server.jsonl` (꺼낸 파일도 집계 뒤 지운다)
  - 지우기(최종 평가 2026-12-09 집계 뒤): `.env`의 `TRACE_ENABLED`를 비운 뒤 `docker compose stop app && docker compose rm -f app && docker volume rm passform_trace_data && docker compose up -d app`. 꺼낸 사본도 `rm ~/trace-server.jsonl`로 지운다. DB 백업에는 추적 기록이 들어가지 않는다.

- 디스크 확인: `df -h /`로 남은 공간을, `docker system df`로 이미지·컨테이너·볼륨이 차지한 양을 본다.
- 사용 경험 평가 켜기·끄기(테스트 기간 한정): `.env`의 `EXPERIENCE_SURVEY_ENABLED`를 `true` 또는 `false`로 바꾼 뒤 `docker compose up -d app`으로 app만 다시 띄운다. 켠 시각과 끈 시각은 `docs/experience_survey.md`의 기록 칸에 적는다. 켜기 전에 그 문서의 제외 목록을 확정한다.

- 로그인 없는 체험 켜기·끄기(공모전 기간 한정, SPEC 4절): `.env`의 `GUEST_TRIAL_ENABLED`를 `true` 또는 `false`로 바꾼 뒤 `docker compose up -d app`으로 app만 다시 띄운다. 켜면 홈의 "서비스 둘러보기"가 "로그인 없이 체험"으로 바뀐다. 끄면 남은 체험 세션도 바로 쓸 수 없다. 체험 사용자와 그 데이터는 스위치와 관계없이 마지막 요청 24시간 뒤 10분 주기 작업이 지운다. 시작 한도(접속 IP당 1분 5회·하루 20회)와 AI 결과 탐색 한도(체험 사용자당 하루 10회, 전체 하루 300회)는 app 메모리에 있어 다시 띄우면 처음부터 센다. AI 한도는 `.env`의 `GUEST_TRIAL_ANALYSIS_PER_USER`·`GUEST_TRIAL_ANALYSIS_TOTAL`로 바꿀 수 있다(비우면 10·300). 시작 한도는 `GUEST_TRIAL_START_PER_MINUTE`·`GUEST_TRIAL_START_PER_DAY`로 바꾼다(비우면 5·20). 현장에서 같은 와이파이를 써서 시작이 막히면 `.env`의 `GUEST_TRIAL_START_PER_DAY`를 올리고 app만 다시 띄운다.
  - 남은 체험 사용자 수 확인: `docker compose exec db sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "select count(*) from users where oauth_provider = '"'"'guest'"'"'"'`
- 세션은 메모리에 있어서 app을 다시 띄우면 모두 다시 로그인한다. 체험 세션도 끝나며, 그 체험 데이터는 마지막 요청 24시간 뒤 지워진다.
- 로그인 세션 유지 시간: Google 로그인 세션은 요청이 12시간 없거나 로그인한 지 24시간이 지나면 끝난다. 바꿀 때는 `.env`에 `SESSION_IDLE_TIMEOUT`(기본 `12h`)·`SESSION_MAX_AGE`(기본 `24h`)를 넣고 app만 다시 띄운다(그때 모두 다시 로그인한다). 체험 세션은 이 값과 관계없이 유휴 24시간이다.
- DB 백업: `mkdir -p ~/passform-backups`를 한 번 하고 `crontab -e`에 아래 한 줄을 넣는다. 서버 시계는 UTC라 한국 시각 03:30이다. 백업은 7일 보관한다.

  ```
  30 18 * * * $HOME/Passform/deploy/backup.sh >> $HOME/passform-backups/backup.log 2>&1
  ```

- 백업은 같은 서버에 있으므로 서버를 잃으면 함께 잃는다. 필요하면 EBS 스냅샷을 콘솔에서 따로 건다.
- 복원: app을 멈추고 한 트랜잭션으로 복원한 뒤 다시 띄운다. 복원 중에는 서비스가 멈추고, 실패하면 트랜잭션이 되돌려져 원래 데이터가 남는다.

  ```sh
  cd ~/Passform/deploy
  docker compose stop app
  docker compose exec -T db sh -c 'pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --clean --if-exists --single-transaction' < 백업파일.dump
  docker compose start app
  ```

### 배포 전 확인

- 배포 방식: 백엔드는 서버 1대(EC2, docker compose)라 위 명령으로 사람이 다시 배포한다. 프론트는 `main`에 머지되면 Vercel이 자동으로 배포한다. CI(GitHub Actions)는 PR과 `main`에서 빌드와 시험만 하고 배포하지 않는다(ARCHITECTURE 10절 배포 결정, `.github/workflows/ci.yml`).
- 그래서 백엔드가 바뀐 PR을 머지한 뒤 서버를 다시 배포하기 전까지는 새 화면과 옛 서버가 어긋날 수 있다.
- 모델·프롬프트·RAG 설정·판정 규칙을 바꾼 배포는 아래 네 가지를 지킨다. 그 밖의 코드 변경은 1만 확인한다. evals를 돌리는 시점은 `evals/EVAL_DESIGN.md` 4절 "주기"를 따른다.
  1. 배포할 `main` 커밋의 CI가 성공했다(골든 테스트를 포함한 전체 시험).
  2. 그 `main` 커밋으로 evals를 live로 돌려 `evals/results/history.csv`에 남겼고, 절대 규칙 지표(근거 없는 숫자, 개인정보 외부 전송, 인젝션 실패, 근거 범위 위반)가 0건이다.
  3. 이미 목표를 달성한 지표가 직전 배포 때의 측정보다 `evals/EVAL_DESIGN.md` 6절의 허용 오차를 넘게 떨어지면 배포를 보류한다.
     - `evals/EVAL_DESIGN.md` 6절에 허용 오차가 없는 지표(근거 인용률 등)는 직전보다 떨어지면 사람이 원인을 보고 배포 여부를 정해 4번처럼 기록한다.
  4. 보류를 풀고 배포할 때는 사람이 근거를 PR이나 아래 기록에 남긴다.
- 기록
  - 2026-11-26 파서·매처 모델 상향(#173): live 3회(`2026-11-26T0508`·`T0513`·`T0518`) 뒤 다시 배포.
  - 2026-12-04 개선 회차 R2(#208): 기준점과 같은 환경에서 live 3회(`2026-12-04T1241`·`T1342`·`T1349`. `T1249`는 `llm_unavailable`로 제외).
  - 2026-12-07 개선 회차 R3(#215): 기준점과 같은 환경에서 live 3회(`2026-12-06T1419`·`T1424`·`T1428`) 뒤 다시 배포.
  - 2026-12-08 개선 회차 R4(#220): 기준점과 같은 환경에서 live 3회(`2026-12-07T1939`·`T1945`·`T1951`), 주제 분류 정확도는 합의 라벨 재생(`2026-12-08T0806`) 뒤 다시 배포(서버 `b8cf28d`).
- 배포 뒤 확인은 이 절 맨 위의 `docker compose logs`와 5절의 `/health`로 한다.

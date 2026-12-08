# 위임 기록: AI 결과 탐색 추적 기록 (#182, PR #184)

사후 정리다. 머지 뒤인 2026-12-07에 PR 본문·리뷰·커밋·이슈 본문과 발행한 위임 프롬프트를 읽고 정리했다. 작업 기간은 2026-11-29~11-29다(한국 시간).

작성: 위임 프롬프트는 프롬프트 세션이 초안을 쓰고 사람이 검토해 발행했다. 이 기록은 작업 세션이 위 자료와 프롬프트 세션의 대조 메모(공개하지 않는 로컬 기록)를 읽고 정리했고, 사람이 검토한다. 2026-12-07.

## 위임 범위

AI 결과 탐색(`POST /forms/{form_id}/analyze`) 요청마다 추적 기록 한 줄을 JSON Lines 파일에 남긴다. 강의 90 최종 평가의 필수 항목이다. 정본은 SPEC 5절 운영의 "추적 기록" 줄(지금 main 389행)과 ARCHITECTURE 8절이다. 새 AC는 만들지 않았다.

- 서버: 기록기(설정으로 켜고 끄며 기본은 꺼짐), 단계별 기록(범위·파싱·보정·되묻기·매칭·판정·요약), 요청 안의 LLM·임베딩 호출 모음, 버전 정보(커밋·프롬프트 해시·모델), 가명 사용자 키
- 같이 한 것: 임베딩 호출 토큰이 로그에 -1로 찍히던 것 바로잡기, 괄호 지역번호 전화번호(`(02) 123-4567`, `(031)123-4567`) 가림
- 배포: 운영 볼륨 `trace_data`, 이미지에 커밋을 넘기는 빌드 인자
- 문서: ARCHITECTURE 8절, README 사용자 가이드, SPEC 5절 운영 한 줄, 처리방침 3절·시행일·변경 이력
- 팀이 로컬에서 실행한 기록 6줄(`logs/trace.jsonl`) 커밋

## 사람 결정

작업 전(2026-11-29) 객관식으로 정했다.

| 질문 | 답 |
|---|---|
| 어디서 기록하나 | 로컬과 운영 서버 모두 같은 코드. 로컬은 저장소 `logs/trace.jsonl`에 이어 쓰고 커밋한다. 운영 서버는 Docker 볼륨 안에만 쓰고 저장소에 넣지 않는다(팀이 SSH로 연다) |
| 응답자가 쓴 글 | 넣지 않는다(응답 값, 근거 발췌, 주제·의견 요약문). 개수·길이·응답 ID·주제 라벨만 넣는다 |
| 사용자 식별자 | 서버 비밀값으로 만든 HMAC-SHA256 가명 키. 비밀값이 없으면 `null` |
| 보관 | 운영 서버 파일은 최종 평가(2026-12-09) 집계 뒤 사람이 지우고, 팀 두 사람만 연다. 처리방침에 적는다 |

작업 중 정한 것: 사람 확인에서 남은 기록 6줄을 모두 커밋한다(3회차).

승인한 기존 시험 변경은 없다. 기존 시험·골든·판정 기준 파일은 바꾸지 않았다(PR 본문).

## 검증 루프

| 회차 | 무엇을 했나 | 결과 | 다음 회차에서 고친 이유 |
|---|---|---|---|
| 1 | 구현과 새 시험(커밋 전). 사람 확인 전에 프롬프트 세션이 작업 폴더의 변경을 대조 | 사람 결정대로였다. 지적 1건: 기록기가 오류 코드의 HTTP 상태를 얻으려고 advice의 `statusOf`를 public으로 바꿔 썼다. 작업 세션도 1건을 찾았다: 시험이 `.env`의 `TRACE_ENABLED`를 읽어 `logs/trace.jsonl`에 12줄을 썼다 | HTTP 상태 매핑은 advice에서만 한다(AGENTS 5절). 시험이 저장소의 기록 파일을 바꾸면 안 된다 |
| 2 | 기록의 `error`에서 `http_status`를 빼고 `code`만 남김, `statusOf`는 원래대로. 시험용 `src/test/resources/config/application.properties`로 시험에서는 늘 기록을 끄고 README에 한 줄 | `.env`에 `TRACE_ENABLED=true`를 둔 채 빌드해도 `logs/trace.jsonl`은 0바이트 그대로였다(PR 본문) | — |
| 3 | 사람이 로컬에서 서버와 화면을 띄워 탐색 도우미에 질문 | 폼 내용이 계획과 달라(AI 요약 꺼짐 등) 질문을 바꿨다. 건수, 요약 꺼짐 되묻기, 범위 되묻기 줄을 남겼다. AI 요약을 켠 새 폼에서는 "신청 동기를 요약해줘"가 문항 "신청 동기를 적어 주세요"를 찾지 못해 `unknown_condition`으로 되물었고, 제안 버튼(`{context}`)으로 요약 줄을 남겼다. 작업 세션이 6줄을 두 폼의 DB 답 15개와 대조해 응답 텍스트가 없음을 보였다(겹친 것은 제작자가 만든 선택지 하나). 가명 키는 같은 값이었고 임베딩 토큰은 실제 값이었다. 사람이 6줄 모두 커밋하기로 했다 | 문항 문구 일부로 부른 요약은 이 PR 범위가 아니라 고치지 않았다(알려진 한계) |
| 4 | 커밋 5개, PR | CI(`build`, `frontend`, Vercel) 성공. 팀원 승인(의견 없음), 머지 | — |

외부 검토(Codex) 기록은 없다. 회차 안의 실패·재시도는 프롬프트 세션 메모에 남은 것만 적었다.

## 지시와 다르게 한 것

| 내용 | 이유나 결과 |
|---|---|
| 기록의 `error`를 `{code, http_status}`가 아니라 `{code}`만 | 1회차 지적. HTTP 상태 매핑은 advice에만 둔다 |
| `input.kind`에 `invalid`를 더하고, 형식 오류 요청은 본문 없이 글자 수(`body_chars`)만 남김 | PR 본문 "남기지 않는 것"에 형식 오류 요청의 본문을 적었다 |
| 소유 확인 전에 끝나는 401·403·404는 기록하지 않음 | 프롬프트가 판단을 맡긴 부분. 분석을 하지 않은 요청이라서(PR 본문) |
| 임베딩 토큰 수정을 따로 커밋하지 않고 추적 기록 커밋에 같이 넣음 | 같은 파일을 고쳐서(프롬프트 세션 메모) |

## 결함 주입

기록 없음. 위임 프롬프트에 결함 주입 단계가 없었고, PR 본문에도 없다.

## 시험

- `.\gradlew.bat cleanTest build`: 1038건, 실패·오류·건너뜀 0, 골든 66, 라인 커버리지 97.38%(PR 본문)
- 새 시험(PR 본문)
  - `AnalysisTraceTest` 12건: 시드 `form_summary.json`으로 count·요약·의견·되묻기·파서 실패·503·400·가림·남의 폼·기록기 없음. 요약 줄에 시드 답 텍스트·발췌·요약문이 없음을 실제 문자열로 확인
  - `JsonlAnalysisTracerTest` 9건: 꺼짐, 한 줄, 동시 쓰기, 쓰기 실패, 가명 키, 비밀값 없음, 버전, 해시 줄바꿈, 커밋
  - `LlmCallLogTest` 5건: 임베딩 토큰, 응답 토큰, 실패, 수집 없음, 분석 줄 안의 호출
  - `ContactMaskerParenthesesTest` 20건
- 프론트(처리방침 HTML만 바뀜): lint·typecheck·build 통과, `npm test`와 `npm test -- --maxWorkers=2 --minWorkers=1` 모두 62파일 610건 통과(PR 본문)

## 측정

기록 없음. 성능·정확도를 재는 단계가 없는 작업이다.

참고로 팀 실행 기록 6줄은 count 1, 되묻기 4(범위, AI 요약 꺼짐 2, 요약 대상 미일치), 요약 1(주제 3개, LLM·임베딩 호출 5건)이다. `versions.commit`은 커밋 전에 실행해서 `eec5367`이다(PR 본문).

## 알려진 한계·미룸

- "신청 동기를 요약해줘"처럼 문항 문구 일부로 부른 요약은 `unknown_condition`으로 되묻는다(기록 5번째 줄). 이 PR에서는 고치지 않았다. 이 질문은 뒤에 평가셋 e38(PR #191)이 됐고 개선 회차 R3(PR #215)가 다뤘다.
- 운영 서버 적용(환경변수 `TRACE_ENABLED`·`TRACE_PSEUDONYM_KEY`, 볼륨, 빌드 인자 `GIT_COMMIT`)은 머지 뒤 사람이 한다. 사람이 2026-12-01에 재배포했다고 알렸으나, 명령 출력과 운영 기록 한 줄은 받지 않았다(프롬프트 세션 메모).
- 운영 서버 파일은 최종 평가 집계 뒤 사람이 지운다.

## 수용 판단

- **판정:** 수용.
- **근거:** 사람 결정 4개와 다른 설계가 없었고, 프롬프트 세션 대조의 지적 1건을 고쳤다. 사람이 로컬 실제 실행으로 남긴 6줄은 작업 세션이 DB의 답과 대조해 응답 텍스트가 없음을 보였고, 사람이 6줄 모두 커밋하기로 정했다. CI가 성공한 뒤 팀원이 승인하고 머지했다(2026-11-29).

## 원본 프롬프트

공개하지 않는 로컬 파일을 가리키는 줄이 없어 뺀 줄은 없다. 실제로 붙여 넣은 그대로다.

`````text
Passform(C:\Opinio) 작업이다. AI 결과 탐색(POST /forms/{form_id}/analyze) 요청마다 추적 기록(trace) 한 줄을 JSON Lines 파일에 남긴다. 강의 90 최종 평가 필수 항목이다(요청 id·시각·입력·단계별 실행 결과·출력·커밋·모델 식별자·지연·오류 여부, API 키·인증 토큰·실명·연락처는 기록하지 않음, 누적한 trace.jsonl을 저장소에 커밋). 서브에이전트는 쓰지 않는다. 셸은 Windows PowerShell 5.1, Bash 도구도 있음.

# 작업 위치
- 이슈 1개를 먼저 만든다: 제목 "[feat] AI 결과 탐색 추적 기록", 본문은 README 이슈 템플릿(아래 사람 결정 요약, 같이 할 것: 볼륨·열람 방법·ARCHITECTURE 8절·임베딩 토큰·괄호 지역번호 가림·처리방침). 번호를 아래 (#N)에 쓴다.
- git fetch origin → git worktree add -b feat/analysis-trace C:\Opinio\_local\wt-trace origin/main. 이후 작업은 그 폴더에서만.
- C:\Opinio\.env를 worktree 루트로 복사(값은 출력하지 않는다). frontend/.env.example을 frontend/.env로 복사. 두 .env는 worktree를 지울 때까지 둔다.

# 사람 결정 (바꾸려면 멈추고 묻는다)
1. 로컬과 운영 서버 모두 같은 코드로 기록한다. 켜고 끄기·경로는 설정으로(기본은 꺼짐 — 시험·CI가 파일을 쓰지 않게). 로컬 개발은 저장소의 logs/trace.jsonl에 이어 쓴다(이 파일을 커밋). 운영 서버는 Docker 볼륨 안의 파일에만 쓰고 저장소에 넣지 않는다(팀이 SSH로 열람).
2. 응답자가 쓴 글에서 나온 텍스트는 넣지 않는다: 근거 발췌(excerpt), 주제 요약문(themes[].text), 의견 요약문(topic.text), 응답 값. 대신 개수·길이·응답 ID·주제 라벨만. 개인정보 문항 값은 당연히 없다.
3. 사용자 식별자는 가명 키: 서버 비밀값(새 환경변수)으로 만든 HMAC-SHA256(user_id)의 앞부분(예: "u_" + 12자). 비밀값이 없으면 사용자 칸은 null로 두고 나머지는 그대로 기록한다. 실제 user_id·이메일·이름은 넣지 않는다.
4. 운영 서버 파일은 최종 평가(2026-12-09) 집계 뒤 사람이 지우고, 열람은 팀 두 사람만. 처리방침에 이 내용을 적는다.

# 기록 형식 (기본값 — 더 나은 방법이 있으면 보고 때 말한다)
- 한 요청 = 한 줄 JSON(UTF-8, 끝에 줄바꿈). 필드(이름은 정해도 됨, 보고에 표로):
  - request_id(UUID), ts(UTC ISO-8601), form_id, user(가명 또는 null), input: {kind: "query"|"context", query(전화번호·이메일 가림 적용), context(context 요청일 때)}
  - stages: 단계별 결과와 소요 ms — scope(버전 범위 되묻기 여부), parse(시도 횟수, 파서 출력 JSON 또는 실패 사유), correction(보정 뒤 context, 무엇이 바뀌었는지), clarify(사유 reason과 몇 번째 판정에서 났는지 — 없으면 null), match(조건별 form_version·question_id·kind·option, 규칙/LLM 어느 쪽인지 알 수 있으면 함께), evaluate(count, not_evaluable_count, 버전별 판정 불가, response_ids 개수와 ID), summary(status, excluded_no_consent_count, items의 target question_id·주제 label·count·response_ids, evidence는 response_id만 — 텍스트 금지, topic은 query 표현과 evidence response_id만)
  - output: {status: ok|clarify, operation, count, reason}
  - llm_calls: [{purpose, model, elapsed_ms, input_tokens, output_tokens, total_tokens, error(예외 클래스 이름 또는 null)}] — 이 요청 안에서 일어난 모든 LLM·임베딩 호출
  - versions: {commit, prompt_version(parse_query.md의 값), prompts: {파일 이름: 내용 sha256 앞 12자}(버전 표기가 없는 프롬프트도 구분되게), rag(config/rag.yaml sha256 앞 12자), models(용도별 모델 ID)}
  - latency_ms(요청 전체), error({code, http_status} 또는 null — 메시지·스택은 넣지 않는다)
- 성공·되묻기·오류(400 invalid_context, 503 llm_unavailable 등) 모두 한 줄씩. 소유 확인 전에 끝나는 401·403·404는 기록하지 않아도 된다(판단해서 보고).
- 기록 실패(디스크·권한)는 분석 응답을 바꾸지 않는다: 경고 로그 한 줄(경로·예외 클래스만)만 남기고 계속.
- 동시 요청에도 줄이 섞이지 않게 쓴다(한 줄을 한 번에 append, 동기화).

# 구현 방식 (기본값)
- AnalysisService 생성자는 바꾸지 않는다(시험 9곳·골든 실행기 2곳이 7인자 생성자를 직접 부름 — 판정 기준 파일이라 못 고침). 기록기는 setter 주입 + 기본 no-op(선례: SubmissionService.setStorageRules와 FormStorageRules.NONE). 기존 시험은 그대로 통과해야 한다.
- 요청 안의 LLM 호출을 모으는 방법: 요청 범위의 수집기(예: analyze 시작에 열고 finally에서 닫는 ThreadLocal 또는 명시적 전달). OpenAiClient·OpenAiQueryParser의 기존 llm_call 로그는 그대로 두고, 같은 값을 수집기에도 보고한다. LLM 호출은 llm 패키지에만 둔다는 AGENTS 5절 규칙을 지킨다(수집기는 llm 밖 공통 위치여도 되지만 LLM 호출 코드는 옮기지 않는다).
- 설정 키는 passform.* 접두어(application.properties) + 환경변수(예: TRACE_ENABLED, TRACE_PATH, TRACE_PSEUDONYM_KEY). 이름은 정해도 됨.
- 커밋: 로컬은 실행할 때 알 수 있는 방법(예: 환경변수가 없으면 시작할 때 git rev-parse --short HEAD 한 번, 실패하면 "unknown"), 운영 이미지는 .git이 빌드에 없으므로 빌드 인자로 넘긴다(Dockerfile ARG → ENV, deploy/compose.yml build.args, deploy/README.md 7절 재배포 명령에 커밋을 넘기는 방법). 새 Gradle 플러그인·의존성은 넣지 않는다.
- 운영 볼륨: deploy/compose.yml app에 이름 있는 볼륨(예: trace_data)을 /app/logs 같은 경로에 연결. 런타임 사용자 passform이 쓸 수 있게 Dockerfile에서 그 폴더를 만들고 소유자를 맞춘다(이름 있는 볼륨은 처음 만들 때 이미지 폴더의 소유자를 따른다 — 확인해서 보고). deploy/.env.example에 새 환경변수 이름(값은 비움, 가명 키는 "임의의 긴 문자열" 안내).

# 같이 할 것 (계획 G6·D3·D9·F14)
- D9: 임베딩 호출의 토큰이 -1로 찍히는 것 — 임베딩 응답의 usage 필드 이름(prompt_tokens·total_tokens)에 맞춰 로그와 trace 모두 바른 값.
- F14: ContactMasker가 괄호 지역번호 "(02) 123-4567"·"(031)123-4567"도 가린다. 기존 가림 동작·시험(골든 contact_masked_in_long_answer 포함)은 그대로 통과해야 한다. 새 시험으로 확인. 숫자만 있는 다른 답(학번·날짜·"(1) 2) 3)" 같은 번호 매기기)을 잘못 가리지 않는지도 시험.
- D3: docs/ARCHITECTURE.md 8절을 실제 코드에 맞춘다(llm_call 로그 + 분석 요청마다 trace 한 줄, 무엇을 남기고 무엇을 남기지 않는지, 임베딩 토큰 문장 갱신).
- G6·A1: README에 "추적 기록" 짧은 절 — 로컬에서 켜는 법(환경변수), 파일 위치(logs/trace.jsonl), 한 줄 예시(가짜 값), 운영 서버에서 보는 법(docker compose exec … 로 tail, 또는 볼륨 경로), 커밋하는 것은 팀 실행분뿐이라는 점.
- 처리방침 frontend/public/privacy.html: 3절 표에 행 하나 — 항목(AI 결과 탐색 기록: 제작자가 쓴 질문 문장(전화번호·이메일 가림), 해석 결과·매칭된 문항과 건수, 처리 시간·오류, 가명 처리한 사용자 키. 응답 내용은 남기지 않음), 언제(제작자가 AI 결과 탐색을 쓸 때), 목적(오류 확인과 AI 품질 개선, 과목 최종 평가), 보유와 파기(최종 평가 집계 뒤 삭제, 팀 두 사람만 열람). 시행일과 변경 이력 절을 갱신(다른 문장은 바꾸지 않는다). 5절 OpenAI 행은 바뀌는 게 없으면 그대로.
- docs/SPEC.md 5절 "운영"에 한 줄(분석 요청마다 추적 기록을 남기고 응답 원문은 남기지 않는다는 사실). SPEC은 CRLF — 편집 도구로만, Bash sed 금지, 고친 뒤 CR 수 = LF 수 바이트 확인. AC 번호·판정 문장은 새로 만들지 않는다.
- .gitignore: logs/trace.jsonl은 추적 대상이어야 한다(다른 logs/* 산출물이 생기면 그것만 무시).

# 시험 (새 파일만)
- 기록기: 꺼져 있으면 파일을 만들지 않음, 켜면 한 줄 JSON, 동시 쓰기에서 줄이 깨지지 않음, 쓰기 실패해도 예외가 밖으로 안 나감.
- 분석 경로(모의 파서·매처·LLM, 기존 시험처럼 만들어 setter로 기록기 주입): 성공(count)·요약(summarize)·되묻기·LLM 실패(503) 각각 한 줄씩 남고, 필수 필드가 있음. 요약 경로의 줄에 시드 응답의 답 텍스트·근거 발췌·요약문 문자열이 들어 있지 않음(must_not_contain 식으로 실제 문자열로 확인). 질문 속 전화번호·이메일이 가려짐. 가명 키는 같은 사용자에 같은 값, 다른 사용자에 다른 값, 비밀값 없으면 null.
- 기존 시험·골든·기대값·단언·skip은 바꾸지 않는다. 깨지면 구현을 고치고, 시험을 바꿔야만 통과하면 멈추고 묻는다.

# 확인
- .\gradlew.bat cleanTest build(DB 필요 — docker ps로 5432를 보고, 떠 있는 Passform DB 컨테이너를 쓰거나 비었으면 worktree에서 docker compose up -d db). test-results XML 합계(실패·오류·건너뜀)와 골든 수, 커버리지를 보고.
- 프론트는 바꾸지 않는 것이 기본(처리방침 HTML만 frontend/public). frontend에서 npm run lint·typecheck·build와 npm test 및 npm test -- --maxWorkers=2 --minWorkers=1 결과도 함께 보고(이 PC는 그냥 npm test가 시간 초과로 실패할 때가 있음).
- git diff --name-only origin/main 목록. 판정 기준 파일(AGENTS 4절 목록)이 없어야 한다.

# 사람 확인 — 로컬 실제 실행 (시험이 끝나면 멈춘다, push 전)
- worktree .env에 TRACE_ENABLED=true(와 가명 키 임의값)를 넣고 .\gradlew.bat bootRun(8080 — 쓰이면 멈춤). frontend/.env의 VITE_USE_API=true로 npm run dev -- --port 5188. OPENAI_API_KEY는 OS 환경변수에 있음(값을 출력하지 않는다).
- 사람이 할 것(세션은 주소와 순서를 적어 준다): 로그인 → 팀 시험용 폼을 하나 만들어 배포(학과 단일 선택·지원 동기 장문, AI 요약 켬) → 시크릿 창에서 가짜 응답 3건(이름 등은 김예시 같은 가짜, AI 요약 동의) → 결과 화면 탐색 도우미에 직접 입력: "소프트웨어학과 지원자 몇 명?", "지원 동기 요약해줘", "버전 1만 분석해줘"(되묻기).
- 그 뒤 세션이 logs/trace.jsonl 마지막 3줄을 보여 준다(가명 키 외 개인정보·응답 텍스트가 없는지 사람이 눈으로 확인). 통과면 이 줄들은 팀 실행분이라 커밋 대상이다.
- 사람이 "좋아"라고 하기 전에는 커밋·push하지 않는다.

# 커밋과 PR (사람 확인 뒤)
- git add는 경로를 하나씩 명시, git diff --cached --name-only 확인 뒤 커밋. _local/·docs/SPEC_followups.md·.env 넣지 않음. 에이전트 이름·서명·Co-Authored-By 없음. 커밋은 작업 단위로(예: "feat: 분석 요청 추적 기록 (#N)", "fix: 괄호 지역번호 가림 (#N)", "fix: 임베딩 토큰 로그 필드 (#N)", "chore: 추적 기록 볼륨과 커밋 정보 (#N)", "docs: 추적 기록 안내와 처리방침 (#N)", "chore: 팀 시나리오 추적 기록 (#N)") — 각 50자 이내, 파일명 금지.
- push 전 git fetch origin, main이 eec5367에서 바뀌었으면 git merge-tree --write-tree --name-only origin/main HEAD로 충돌 확인, 충돌이면 멈추고 묻는다.
- PR: 제목 "[feat] AI 결과 탐색 추적 기록 (#N)", base main, 리뷰어 Psoyeon1117, 본문 README PR 템플릿 + "Closes #N". 본문: 사람 결정 4개, 기록 필드 표, 남기지 않는 것, 가명 키 방식, 운영 서버 적용 방법(새 환경변수·볼륨·재배포 때 커밋 넘기기 — 머지 뒤 사람이 재배포), 처리방침 변경, 같이 한 것(D3·D9·F14), 시험 결과. @ 언급 없음.
- PR을 만든 뒤 CI가 끝날 때까지 보고 결과를 보고한다. 머지·운영 서버 재배포는 하지 않는다. bootRun·dev 서버는 켜 둔 채 보고하고, 끄라고 하면 끈다.

# 절대 규칙
- git stash 금지(모든 worktree가 공유). git -C C:\Opinio 쓰기 금지. C:\Opinio 본 폴더 파일을 바꾸지 않는다(.env는 읽어서 복사만).
- 판정 기준 파일(AGENTS 4절: 기존 시험, tests/java 골든, golden_cases.yaml, data/seed, 스키마 3개, prompts 파일 전체, config/rag.yaml, evals 판정 파일)은 고치지 않는다. 프롬프트 파일·rag.yaml은 읽어서 해시만 낸다.
- 키·토큰·쿠키·요청 헤더·실명·연락처를 trace와 로그에 남기지 않는다. OPENAI_API_KEY 등 값은 출력하지 않는다.
- 새 Gradle 플러그인·npm 패키지 금지. 운영 서버에 접속하지 않는다.

# 중단 조건 (멈추고 객관식으로 묻는다, 추천안을 첫 번째에 "(추천)")
- 기존 시험·골든을 바꿔야만 통과할 때, AnalysisService 생성자를 바꿔야 할 것 같을 때, 사람 결정과 다른 설계가 필요할 때, 판정 기준 파일을 건드려야 할 때, 포트·DB·Flyway 문제, PR 전 main과 충돌, 같은 실패로 3회차를 넘길 때.

# 보고 형식 (멈출 때마다, 25줄 안)
- 이슈 번호, 브랜치·커밋, 바뀐 파일 목록, 기록 필드 표(짧게), 시험 결과(gradle XML 합계·골든·커버리지, 프론트 결과), SPEC CR/LF, 사람 확인 방법 또는 PR 번호·CI, 운영 적용에 사람이 할 일(새 환경변수 이름·볼륨·재배포 명령), 판단한 것.
`````

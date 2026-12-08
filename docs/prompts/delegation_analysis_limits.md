# 위임 기록: AI 결과 탐색 질문 길이와 출력 토큰 상한 (#192, PR #195)

사후 정리다. 머지 뒤인 2026-12-07에 PR 본문·리뷰·커밋·이슈 본문과 발행한 위임 프롬프트를 읽고 정리했다. 작업 기간은 2026-12-01~12-01이다(한국 시간).

작성: 위임 프롬프트는 프롬프트 세션이 초안을 쓰고 사람이 검토해 발행했다. 이 기록은 작업 세션이 위 자료와 프롬프트 세션의 대조 메모(공개하지 않는 로컬 기록)를 읽고 정리했고, 사람이 검토한다. 2026-12-07.

## 위임 범위

AI 결과 탐색(`POST /forms/{form_id}/analyze`)의 질문 길이와 LLM 출력 토큰에 상한을 둔다. 강의 90의 자원 소비 제한에 대한 대응이다. 정본은 SPEC 5절 analyze 행(지금 main 260행)과 전송 범위 문단(358행), ARCHITECTURE 5절 "입력·출력 상한"(75행)과 6절 실패 처리 표다. 새 AC는 만들지 않았다.

- 서버: 질문 500자 상한(파서를 부르기 전에 거름), OpenAI Responses API 요청에 용도별 `max_output_tokens`(`OpenAiClient`, `OpenAiQueryParser`), 출력 잘림(`status: incomplete`)을 명시적인 실패로
- 화면: 탐색 도우미 입력칸 "응답에 대해 묻기" `maxLength` 500
- 문서: SPEC 5절, `docs/api/analyze_api.md`, ARCHITECTURE 5·6절

## 사람 결정

| 질문 | 답 |
|---|---|
| 질문 상한 | 500자, `String.length()`로 센다(`AnswerValidator`, 화면 `maxLength`와 같은 단위). 서버가 받은 문자열 그대로 잰다 |
| 넘으면 | 빈 질문과 같은 `400 invalid_context`. 새 오류 코드를 만들지 않는다 |
| 화면 | 입력칸 `maxLength` 500. 새 안내 문구는 넣지 않는다 |
| `{context}` 요청 | 이번 범위 밖. 요청 본문 2MB 상한만 둔다 |
| 사용자별·폼별 분석 횟수 제한 | 하지 않는다(ARCHITECTURE 5절 2026-11-18 결정 그대로) |
| 머지 시기 | 강의 90 기준점을 재기 전. 기준점 뒤에는 제품 코드를 바꾸지 않는다 |
| 용도별 출력 상한(작업 중 객관식) | 시작값(parse_query 1,000 / match_conditions 2,000 / classify_themes 4,000 / 요약 1,000)이 추정 최악 출력의 4배에 못 미쳐 작업 세션이 물었다. parse_query 3,000, match_conditions 8,000, classify_themes 6,000(모두 세션의 추천안), 요약 1,000 그대로 |

앞의 다섯 개는 작업 전(2026-12-01 저녁) 객관식으로 정했다. 승인한 기존 시험 변경은 없다(PR 본문).

## 검증 루프

| 회차 | 무엇을 했나 | 결과 | 다음 회차에서 고친 이유 |
|---|---|---|---|
| 1 | 구현 전에 용도별 최악 출력을 추정 | 시작값이 추정 최악의 4배에 못 미쳐(위임 프롬프트의 중단 조건) 객관식으로 물음 | 사람이 상한 값을 다시 정함 |
| 2 | 정한 값으로 구현과 새 시험, 사람 확인 단계에서 멈춤. 프롬프트 세션이 작업 폴더를 직접 대조(코드 변경 전부, 결과 XML 합계, SPEC 줄바꿈) | 이슈 #192, 바뀐 12·새 4파일, 1,116건 실패·오류·건너뜀 0, SPEC CR=LF 692, 판정 기준 파일 변경 없음. 지시와 다른 점 1건(아래)을 매처 코드로 확인해 수용을 추천 | — |
| 3 | 사람 확인 뒤 커밋 3개, PR | CI(`build`, `frontend`, Vercel) 성공. 팀원 승인(의견 없음), 머지 | — |

외부 검토(Codex) 기록은 없다.

## 지시와 다르게 한 것

| 내용 | 이유나 결과 |
|---|---|
| 출력이 잘리면 `OpenAiClient`(매처·분류·요약)는 빈 출력을 돌려주지 않고 바로 `503 llm_unavailable` | 위임 프롬프트는 빈 출력 경로로 보내라고 했다. 그런데 매처는 빈 출력을 예외 없이 빈 노드로 읽어 "일치 없음"(→ `unknown_condition`)으로 흘러간다. 지시의 의도("나머지는 503")와 결과가 같다고 보고 수용했다(프롬프트 세션 메모). 파서는 지시대로 빈 출력 → 형식 오류 1회 재호출 → `parse_failed` |

## 결함 주입

기록 없음. 위임 프롬프트에 결함 주입 단계가 없었고, PR 본문에도 없다.

## 시험

- `./gradlew cleanTest build` 성공: 1,116건, 실패·오류·건너뜀 0, 골든 70건 포함, 라인 커버리지 97.43%(PR 본문)
- 새 시험만 더했다(PR 본문)
  - `AnalysisQueryLimitTest`: 500자는 파서를 부르고, 501자는 파서 없이 `invalid_context`, `String.length()` 기준(이모지), 빈 질문은 기존대로, 추적 기록에는 `invalid_context`와 본문 글자 수만 남고 질문 원문은 없다
  - `LlmOutputLimitTest`: 로컬 스텁 서버로 받은 본문의 용도별 `max_output_tokens`, 상한 없는 요청은 키를 보내지 않음, incomplete 처리(503 / 파서 빈 출력 / 로그·`LlmCallLog` error / 재호출 뒤 `parse_failed`)
  - `ExplorePage.queryLimit.test.tsx`: 입력칸 `maxLength` 500
- 프론트: lint·typecheck·build 통과. `npm test -- --maxWorkers=2 --minWorkers=1` 651건 모두 통과. 그냥 `npm test`는 로컬 PC에서 관계없는 시험 6~7건이 5초 시간 초과로 실패했다(실행마다 다른 시험, PR 본문). 최종 판단은 CI로 했다(프롬프트 세션 메모).

## 측정

기록 없음. evals는 OpenAI 비용 때문에 돌리지 않았다(PR 본문). 상한 값의 근거는 측정이 아니라 추정이다.

| 용도 | 상한 | 추정 최악 출력 | 배수 | 근거 |
|---|---|---|---|---|
| parse_query | 3,000 | 약 650 | 4.6× | 500자 질문이 conditions·topic에 거의 그대로 복사됨 |
| match_conditions | 8,000 | 약 2,100 | 3.8× | 조건·버전 한 칸 35~85토큰, 5조건×5버전과 긴 선택지 |
| classify_themes | 6,000 | 약 1,260 | 4.8× | 50건 묶음 × 한 건 약 25토큰 |
| summarize_theme·summarize_topic | 1,000 | 약 210 | 4.8× | 한국어 1~2문장(약 200자) |

(PR 본문. 한글 1글자를 1토큰, 빌더 문항 ID를 약 25토큰으로 보수적으로 잡았다. 참고 관측값은 evals 저장본 `2026-11-17T0651`의 응답 글자 수 최대 parse_query 91, match_conditions 142, classify_themes 584(24건), 추적 기록 출력 토큰 20~49.)

## 알려진 한계·미룸

PR 본문 "알려진 한계"를 옮긴다.

- `{context}` 요청에는 문자열 상한이 없고 요청 본문 2MB만 걸린다. 입력칸 아래 버튼이 문항 문구 전체를 `target`으로 보내므로, 같은 500자를 걸면 긴 문항의 버튼이 깨질 수 있다. (2MB 상한의 출처를 PR 본문은 #188, 위임 프롬프트는 #189로 적었다. #188은 이슈, #189는 그 이슈의 PR이다.)
- 사용자별 분석 횟수 제한은 없다(ARCHITECTURE 5절 결정).
- match_conditions는 조건×버전이 약 25칸을 넘고 선택지 글이 길면 상한에 걸려 503이 될 수 있다.
- 매처의 거절(빈 출력)은 원래부터 "일치 없음"으로 처리된다. 이번 범위 밖이라 고치지 않았고 후속 후보로 남겼다(프롬프트 세션 메모).
- 백엔드 변경이라 서버 재배포가 필요했다(마이그레이션·환경변수 없음).

## 수용 판단

- **판정:** 수용.
- **근거:** 사람 확인 단계에서 프롬프트 세션이 작업 폴더의 코드 변경 전부와 시험 결과를 직접 대조했고, 지시와 다른 점 1건은 매처 코드로 확인해 수용했다. 사람 확인 뒤 PR을 올렸고, CI가 성공한 뒤 팀원이 승인하고 머지했다(2026-12-01).
- **사람 화면 확인:** 기록 없음. 화면 변경은 입력칸 하나라 위임 프롬프트가 로컬 실행 확인을 생략할 수 있게 했다.

## 원본 프롬프트

공개하지 않는 로컬 파일을 가리키는 줄이 없어 뺀 줄은 없다. 기준점 담당을 가리키는 팀원 이름 한 곳을 "팀원"으로 바꿨다. 나머지는 실제로 붙여 넣은 그대로다.

`````text
Passform(C:\Opinio) 작업이다. AI 결과 탐색(POST /forms/{form_id}/analyze)의 질문 길이와 LLM 출력 토큰에 상한을 둔다(계획 F28, 강의 90 자원 소비 제한). 서브에이전트는 쓰지 않는다. 셸은 Windows PowerShell 5.1, Bash 도구도 있음.

# 작업 위치
- 이슈 1개를 먼저 만든다: 제목 "[fix] AI 결과 탐색 질문 길이와 출력 토큰 상한", 본문은 README 이슈 템플릿(아래 사람 결정, 할 일). 번호를 아래 (#N)에 쓴다.
- git fetch origin → git worktree add -b fix/analysis-limits C:\Opinio\_local\wt-llm-limits origin/main. 이후 작업은 그 폴더에서만.
- C:\Opinio\.env를 worktree 루트로 복사(값은 출력하지 않는다). worktree를 지울 때까지 둔다. frontend에서 npm ci(새 패키지 설치 아님).

# 사람 결정 (바꾸려면 멈추고 묻는다)
1. 질문(query) 상한은 500자. 글자는 String.length()로 센다(AnswerValidator.java 74행과 같은 기준, 화면 maxLength와 같은 단위). 서버가 받은 문자열 그대로 잰다.
2. 넘으면 빈 질문과 같은 400 {error: "invalid_context"}. 새 오류 코드를 만들지 않는다(ErrorCode·advice·ApiExceptionHandlerTest 그대로). 파서(LLM)를 부르기 전에 거른다.
3. 화면 탐색 도우미 입력칸(ExplorePage.tsx "응답에 대해 묻기")에 maxLength 500. 새 안내 문구는 넣지 않는다(서버가 400이면 기존 analyzeErrorMessage 문구 그대로).
4. {context} 요청은 이번 범위 밖이다. 입력칸 아래 버튼은 문항 문구 전체를 target으로 보내므로 같은 500자를 걸면 긴 문항의 버튼이 깨질 수 있다. 요청 본문 2MB(#189)만 그대로 두고 PR "알려진 한계"에 적는다.
5. 사용자별·폼별 분석 횟수 제한은 하지 않는다(ARCHITECTURE 5절 2026-11-18 결정 그대로).

# 할 일
A. 질문 길이: AnalysisService.readRequest에 상한 검사(상수 하나, 이름은 정해도 됨). AnalysisService 생성자는 바꾸지 않는다(기존 시험·골든 실행기가 직접 부름).
B. 출력 토큰 상한: OpenAI Responses API 요청에 max_output_tokens를 용도별로 넣는다. OpenAiClient(responseBody)와 OpenAiQueryParser(따로 만드는 본문) 둘 다.
   - 시작값(기본값): parse_query 1,000 / match_conditions 2,000 / classify_themes 4,000 / summarize_theme·summarize_topic 1,000. 실제 용도 이름은 코드에서 확인한다. 정하기 전에 최악의 출력 크기를 추정해 보고한다: 분류는 50건 묶음(ThemeClassifier)의 출력 JSON 모양으로 계산, 매처는 조건 수×버전 수가 큰 경우. 각 상한은 추정 최악값의 4배 이상이어야 한다 — 모자라면 올리고 이유를 보고. 참고 관측값: evals 저장본(evals/stored/2026-11-17T0651) 응답 글자 수 최대 parse_query 91·match_conditions 142·classify_themes 584(24건)·summarize_theme 99·summarize_topic 76, trace 출력 토큰 20~49.
   - LlmRequest는 기존 시험(OpenAiClientTest 35·113행, LlmCallLogTest 110행 — 판정 기준 파일)과 evals 러너(Judge.java 242행)가 7개 값으로 직접 만든다. 7개 값 생성자가 그대로 컴파일·동작해야 한다(예: 값 하나를 더하고 7개 값 보조 생성자를 두어 상한 없음으로, 또는 용도별 상한을 llm 패키지 한 곳에 표로). 방식은 정하고 보고한다. evals 러너 코드는 바꾸지 않는다(judge는 상한 없음으로 그대로).
   - LLM 호출은 llm 패키지에만 둔다(AGENTS 5절).
C. 잘린 출력을 명시적으로 실패로: 응답 status가 "incomplete"(incomplete_details.reason이 max_output_tokens 등)이면 부분 텍스트를 돌려주지 않고 지금 "잘린 출력"과 같은 경로(빈 출력 → 호출하는 쪽 형식 검사 → 파서는 1회 재호출 뒤 parse_failed, 나머지는 503 llm_unavailable)로 보낸다. llm_call 로그와 LlmCallLog(추적 기록의 llm_calls[].error)에 이유가 남게 한다(예: "incomplete"). 키·본문은 여전히 남기지 않는다. OpenAiClient 147행 주석을 실제 동작에 맞춘다. 파서(OpenAiQueryParser)도 같은 처리.
D. 문서(같은 용어가 나오는 곳을 찾아 함께 맞춘다):
   - docs/SPEC.md 5절: analyze 행(246행 부근)의 400 invalid_context 설명에 "query가 500자를 넘을 때" 추가, {context} 문단 또는 전송 범위 문단에 용도별 출력 토큰 상한이 있다는 사실(값은 코드·ARCHITECTURE에). 새 AC는 만들지 않는다. SPEC은 CRLF — 편집 도구로만, Bash sed 금지, 고친 뒤 CR 수 = LF 수 바이트 확인.
   - docs/api/analyze_api.md 18행 부근(400 invalid_context 설명).
   - docs/ARCHITECTURE.md 5절 "호출 상한(구조적)" 줄에 질문 500자·용도별 출력 토큰 상한·잘림 처리, 6절 실패 처리 표에 "출력 잘림" 행이 필요하면.
   - AGENTS.md·README는 바꾸지 않는다(필요해 보이면 멈추고 묻는다).

# 시험 (새 시험만)
- 질문 500자는 통과(모의 파서가 불림), 501자는 INVALID_CONTEXT이고 파서가 한 번도 안 불림, 빈 질문 동작은 그대로. 추적 기록을 주입한 경우 501자 요청 줄에 error.code가 invalid_context이고 질문 원문 전체가 들어가지 않는지(형식 오류 본문은 글자 수만 남기는 기존 규칙)도 확인.
- 요청 본문에 max_output_tokens가 용도별 값으로 들어가는지(기존 시험처럼 로컬 HTTP 서버로 받은 본문 검사) — OpenAiClient·OpenAiQueryParser 둘 다.
- status "incomplete" 응답 → 부분 텍스트를 돌려주지 않음, 로그·LlmCallLog error 값, 파서는 재호출 뒤 parse_failed 경로.
- 화면: 입력칸 maxLength 500(새 시험 파일 또는 새 it — 기존 시험 단언은 바꾸지 않는다).
- 기존 시험·골든·기대값·단언·skip은 바꾸지 않는다. 깨지면 구현을 고치고, 시험을 바꿔야만 통과하면 멈추고 묻는다.

# 확인
- .\gradlew.bat cleanTest build(DB 필요 — docker ps로 5432를 보고, 떠 있는 Passform DB 컨테이너를 쓰거나 비었으면 worktree에서 docker compose up -d db). build/test-results XML 합계(실패·오류·건너뜀), 골든 수, 커버리지를 보고.
- frontend: npm run lint, npm run typecheck, npm run build, npm test 및 npm test -- --maxWorkers=2 --minWorkers=1 결과를 함께 보고(이 PC는 그냥 npm test가 시간 초과로 실패할 때가 있음).
- git diff --name-only origin/main 목록. 판정 기준 파일(AGENTS 4절)이 없어야 한다. evals는 돌리지 않는다(OpenAI 비용, A7 기준점은 팀원이 이 PR 머지 뒤 잰다).

# 사람 확인 (시험이 끝나면 멈춘다, push 전)
- 바뀐 파일 목록, 용도별 상한 값과 근거(추정 최악값 대비 배수), LlmRequest 처리 방식, 문서 diff 요약을 보여 주고 멈춘다. 화면은 입력칸 하나라 로컬 실행 확인은 생략해도 된다(사람이 원하면 그때 띄운다).
- 사람이 "좋아"라고 하기 전에는 커밋·push하지 않는다.

# 커밋과 PR (사람 확인 뒤)
- git add는 경로를 하나씩 명시, git add 성공과 git diff --cached --name-only를 확인한 뒤 커밋. _local/·docs/SPEC_followups.md·.env 넣지 않음. 에이전트 이름·서명·Co-Authored-By 없음. 커밋은 작업 단위로(예: "fix: 탐색 질문 길이 상한 (#N)", "fix: LLM 출력 토큰 상한과 잘림 처리 (#N)", "docs: 질문 길이와 출력 상한 문서 (#N)") — 각 50자 이내, 파일명 금지.
- push 전 git fetch origin, main이 b1813aa에서 바뀌었으면 git merge-tree --write-tree --name-only origin/main HEAD로 충돌 확인, 충돌이면 멈추고 묻는다.
- PR: 제목 "[fix] AI 결과 탐색 질문 길이와 출력 토큰 상한 (#N)", base main, 리뷰어 Psoyeon1117, 본문 README PR 템플릿 + "Closes #N". 본문: 사람 결정 5개, 용도별 상한 표와 근거, 잘림 처리, 바뀐 문서, 시험 결과, 알려진 한계({context} 문자열 상한 없음 — 본문 2MB만, 사용자별 횟수 제한 없음 — ARCHITECTURE 5절 결정), "A7 기준점 전에 머지 부탁(기준점 뒤에는 제품 코드를 바꾸지 않음)". 서버 재배포가 필요하다는 것(백엔드 변경, 마이그레이션·환경변수 없음). @ 언급 없음.
- PR을 만든 뒤 CI가 끝날 때까지 보고 결과를 보고한다. 머지·운영 서버 재배포는 하지 않는다.

# 절대 규칙
- git stash 금지(모든 worktree가 공유). git -C C:\Opinio 쓰기 금지. C:\Opinio 본 폴더 파일을 바꾸지 않는다(.env는 읽어서 복사만).
- 판정 기준 파일(AGENTS 4절: 기존 시험 src/test·frontend *.test.*, tests/java 골든, golden_cases.yaml, data/seed, 스키마 3개, src/response_analysis/prompts 전체, config/rag.yaml, evals 판정 파일)은 고치지 않는다.
- 키·토큰 값을 출력하지 않는다. 새 npm 패키지·Gradle 의존성 금지. OpenAI를 실제로 부르지 않는다. 운영 서버에 접속하지 않는다.

# 중단 조건 (멈추고 객관식으로 묻는다, 추천안을 첫 번째에 "(추천)")
- 기존 시험·골든을 바꿔야만 통과할 때, LlmRequest 7개 값 생성자나 AnalysisService 생성자를 바꿔야 할 것 같을 때, 사람 결정과 다른 설계가 필요할 때(예: 새 오류 코드가 꼭 필요해 보임), 판정 기준 파일을 건드려야 할 때, 추정 최악 출력이 상한 시작값의 1/4을 넘어 값을 크게 올려야 할 때, 포트·DB 문제, PR 전 main과 충돌, 같은 실패로 3회차를 넘길 때.

# 보고 형식 (멈출 때마다, 25줄 안)
- 이슈 번호, 브랜치·커밋, 바뀐 파일 목록, 용도별 상한 표(값·추정 최악·배수), LlmRequest 처리 방식, 잘림 처리, 시험 결과(gradle XML 합계·골든·커버리지, 프론트 두 결과), SPEC CR/LF, PR 번호·CI, 판단한 것.
`````

### 이어서 보낸 지시

- 1회차의 출력 상한 값 질문에 대한 답: 객관식 선택이라 원문 기록 없음(고른 값은 사람 결정 표).
- 2회차 사람 확인 뒤 커밋·PR을 하라는 답: 짧은 답이라 원문 기록 없음.

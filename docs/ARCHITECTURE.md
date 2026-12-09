# Passform 아키텍처

> 11/18 `main` 기준으로 구현과 맞춰 정리했다. 남은 미정은 이슈 #66에서 11/19 이후 정한다: `config/rag.yaml` 1행의 초안 안내와 "임시" 주석, `analyze_response.schema.json` 82행 설명, 임시 매칭 프롬프트 `match_conditions.md`. 강의 6 지침의 절 구성(1~9절)을 따르고, SPEC 25행이 아키텍처로 넘긴 저장 방식을 10절에, 강의 90의 위협 목록을 11절에 더했다.

## 1. 한눈에 보는 데이터 흐름

**AI 결과 탐색:** 제작자 발화 → 범위 판정 → 파싱(`RequestContext`) → 되묻기 → 조건 매칭 → 되묻기 → 조건 평가(`ConditionEvaluator`) → 결과 처리 → 요약(주제 정하기·분류·근거 검색·요약문) → 응답

**폼 수집:** 제작자 빌더(폼 정의 JSON) → 배포(버전 고정) → 공유 링크 → 응답자 작성 → 서버 재검증 → 제출 → 내 폼함·이력 / 결과

## 2. 구성 요소

파일명은 11/18 `main` 기준 실제 이름이다.

| 구성 요소 | 하는 일 | 출처 | 상태 |
|---|---|---|---|
| `domain/analysis/ConditionEvaluator` | 참·거짓·판정 불가, all/any/not | 강의 5 | main에 있음, 수용됨 |
| `src/response_analysis/prompts/parse_query.md`, `schemas/request_context.schema.json` | 파서 프롬프트와 스키마 | 강의 3 | main에 있음. `prompt_version` 2 |
| `src/passform/schemas/form.schema.json` | 폼 정의 | 강의 4 | 저장소에 있음 |
| `llm/QueryParser`(인터페이스, 구현 `llm/OpenAiQueryParser`) | 자연어 → `RequestContext` 원문 | 강의 3·6 | 구현 |
| `service/analysis/QueryText`, `service/analysis/ClarifyRules` | 범위·통계·되살리기 원문 규칙(`QueryText`), 되묻기 표(`ClarifyRules`) | 강의 6 | 구현 |
| `llm/RuleFirstConditionMatcher`(규칙 매칭은 `domain/analysis/LiteralMatcher`), `llm/LlmConditionMatcher` | 규칙 우선, 못 푼 조건만 LLM. 프롬프트는 임시본(`src/response_analysis/prompts/match_conditions.md`). AC21 미달: 개선 회차 R4(2026-12-08, 커밋 5b25087, 평가셋 38건, live 3회) 일치 87.5%·87.5%·87.5%(목표 95%), 오매칭 0%·0%·0%(목표 2.5% 이하). R3(2026-12-06, 5a99c73)은 일치 87.5%·85.0%·87.5%, 오매칭 0%·2.5%·0%. 강의 90 기준점(2026-12-03, ed59326, 3회)은 일치 82.5%·85.0%·87.5%, 오매칭 5.0%·2.5%·0% | 스파이크 | 구현 |
| `domain/form/ResponsePathCalculator` | 분기 경로. 제출 검증과 판정이 공유 | 강의 4 | 구현 |
| `service/analysis/AnalysisService` | 순서 고정 흐름. 파서 출력 스키마 재검증, 형식 오류 1회 재호출(`parse`) | 강의 6 | 구현 |
| `service/analysis/SummaryService`, `llm/ThemeClassifier`, `llm/SummaryWriter` | 요약 | 강의 6 | 구현 |
| `service/SubmissionService`, `domain/form/AnswerValidator` | 제출 재검증 | 강의 4 | 구현 |
| `llm/LlmClient`, `llm/OpenAiClient` | 외부 호출 경계. 테스트는 모의 객체 | AGENTS 5절 | 구현 |
| `frontend/` | React, TypeScript, Tailwind | 강의 4 | 구현 |

**오케스트레이션:** workflow. 별도 프레임워크 없이 함수 조합(5절).

## 3. 도구 목록

**결정(2026-11-04, 사용자): 모델이 도구를 고르는 function calling은 쓰지 않고 코드가 순서를 고정한다.** 2026-11-05 공지에서 이에 대한 다른 요구가 없음을 확인했다.

- 이유: 단계를 미리 열거할 수 있고, 숫자와 대상 응답은 코드가 정해야 한다(절대 규칙 3). 모델이 다음 단계를 정할 지점이 없다.
- 아래 표는 workflow가 코드로 부르는 단계다. 모델이 고르는 도구가 아니므로 설명은 사람이 읽는 문장이다. 시그니처 타입은 온톨로지 클래스 이름을 쓴다.

| 단계 | 시그니처 | 설명 | 부작용 | 외부 전송 |
|---|---|---|---|---|
| parse_query | `(query: string) -> RequestContext` | 자연어 요청을 구조로 바꾼다 | 없음(읽기) | 발화 |
| match_conditions | `(conditions: [string], form: Form) -> [ConditionMatch]` | 조건을 버전별 문항·선택지에 연결한다. 글자가 같으면 규칙으로 풀고 못 푼 조건만 LLM에 보낸다 | 없음(읽기) | 조건, 문항 문구·선택지(개인정보 문항 포함). 응답 값은 보내지 않는다 |
| filter_responses | `(context: RequestContext, matched: [ConditionMatch], responses: [Response]) -> Result` | 조건에 맞는 제출 응답을 고른다 | 없음(읽기) | 없음 |
| select_themes | `(answers: [AnswerChunk]) -> [string]` | 대상 답 전체로 주제 목록을 한 번 정한다(상한보다 1개 적게 요청, "기타" 제외) | 없음(읽기) | classify_themes와 같은 답 |
| classify_themes | `(answers: [AnswerChunk]) -> [ThemeLabel]` | 답마다 select_themes가 정한 주제나 "기타" 중 하나를 붙인다(출력 스키마 enum으로 제한, 코드가 다시 확인). 목록이 비면 부르지 않고 모두 "기타". 개수는 코드가 센다 | 없음(읽기) | AI 요약에 동의한 일치 응답의 대상 문항 답 전체. 개인정보 문항 제외, 전화번호·이메일 가림 |
| search_evidence | `(query: string, answers: [AnswerChunk]) -> [AnswerChunk]` | 요약 근거를 임베딩으로 찾는다 | 없음(읽기) | classify_themes와 같은 범위의 답(임베딩) |
| write_summary | `(evidence: [AnswerChunk], counts: [ThemeLabel]) -> string` | 근거만 보고 요약문을 쓴다 | 없음(읽기) | 근거와 코드가 센 주제별 개수 |

`ConditionMatch`, `AnswerChunk`, `ThemeLabel`은 구현 타입이다(온톨로지 클래스 아님). `AnswerChunk`는 Response의 답 하나를 검색 단위로 본 것이고, `ThemeLabel`은 응답 하나에 붙은 주제 라벨이다.

**구현 위치**

- parse_query → `llm/QueryParser`(구현 `llm/OpenAiQueryParser`)
- match_conditions → `llm/RuleFirstConditionMatcher`(규칙 매칭은 `domain/analysis/LiteralMatcher`), `llm/LlmConditionMatcher`
- filter_responses → `AnalysisService`가 `service/analysis/PathAwareEvaluation`을 부르고, 이것이 분기 경로를 나눠 `domain/analysis/ConditionEvaluator.evaluate(conditions, match, matching, responses)`를 부른다. 코드의 입력은 `ResponseRecord`, 출력은 `EvaluationResult`이고 `count`가 `Result.filtered_response_count`다
- select_themes·classify_themes → `llm/ThemeClassifier`
- search_evidence → `service/analysis/SummaryService`와 `llm/EmbeddingClient`(구현 `llm/OpenAiClient`)
- write_summary → `llm/SummaryWriter`

**쓰기 도구 없음.** 모델 출력으로 데이터가 바뀌는 경로가 없어 사용자 승인 단계가 없다. 분석은 읽기만 하며, 분석 경로가 DB에 쓰지 않음을 테스트로 확인한다.

## 4. RAG

상세는 `config/rag.yaml`.

- 대상: 일치하고 AI 요약에 동의한 응답의 주관식 답. 답 1개 = 1청크.
- 저장소: 없음. 요청마다 임베딩한다. 대상이 조건마다 다르고 응답 원문 임베딩을 남기지 않으려는 선택이다.
- 검색 파라미터: 주제 `top_k 3`, `min_score 0.2` / 의견 `top_k 3`, `min_score 0.35`. 값은 11/05 그대로이고 서버가 `config/rag.yaml`을 그대로 읽는다(`llm/RagConfiguration`). 11/17 evals 베이스라인에서 근거 인용률 100%·의견 검색 재현율 80%로 목표를 충족했다(강의 90 기준점 2026-12-03 live 3회에서도 근거 인용률 96.2%·100%·96.2%, 재현율 80%). 11/17 주제 분류 정확도 75%(목표 80%) 미달의 원인은 검색값이 아니라 분류 방식이라(`evals/EVAL_DESIGN.md` 5절 오류 G, 백로그 6번) 값을 바꾸지 않았다. 개선 회차 R4(2026-12-08, #217)에서 분류를 두 단계로 바꾼 뒤 1회 측정(`2026-12-07T1939`, 합의 라벨 재생 `2026-12-08T0806`)에서 88.6%(39/44)로 목표를 넘었다. 검색값은 그대로다. `rag.yaml` 주석의 "임시" 정리는 #66에서 한다.
- **검색에 맡기지 않고 코드로 강제:** 대상 응답, 건수, 주제별 개수와 순서, 동의 제외, 개인정보 문항 제외(AC87, AC88, AC92).

## 5. 오케스트레이션 — workflow로 충분

- 왜: 작업이 선형이다. 숫자를 코드가 정해야 해서 에이전트 루프를 쓸 이유가 없고, 멀티 에이전트는 조율 비용만 늘린다.
- 멈춤 조건: 되묻기 또는 응답 한 번. 재시도는 파서 형식 오류 1회뿐이다.
- 호출 상한(구조적): 파서 최대 2회(`AnalysisService.parse`), 매처는 규칙으로 못 푼 조건만 LLM에 보내고 못 푼 버전 묶음마다 1회(`RuleFirstConditionMatcher`), 주제 정하기는 문항마다 1회(답 전체, 최대 300건), 분류는 50건 묶음(`ThemeClassifier`), 동의 응답이 300건을 넘으면 LLM 호출 전에 `too_many_responses`(`SummaryService`), 주제 상한 6(`ThemeTally`), 요약문 = 문항 수 × 주제 상한.
- 입력·출력 상한(#192): 질문은 500자(`String.length()`, `AnalysisService.MAX_QUERY_CHARS`)를 넘으면 파서 전에 `400 invalid_context`, 화면 입력칸도 `maxLength` 500. `{context}` 요청은 문자열 상한 없이 요청 본문 2MB(#188)만 걸린다. 출력 토큰 상한(`max_output_tokens`, `llm/LlmOutputLimits`)은 파서 3,000 / 매처 8,000 / 주제 정하기 1,000 / 분류 6,000 / 요약문 1,000이고, 추정 최악 출력(한글 1글자 1토큰, 문항 ID `q_<uuid>` 약 25토큰 — 500자 질문 복사 약 650, 5조건×5버전 약 2,100, 주제 6개×30자 약 200, 50건 묶음 약 1,260, 1~2문장 약 210)의 약 4배 이상이다. 상한에 걸린 응답(`status: incomplete`)은 부분 출력을 쓰지 않는다. 파서는 빈 출력으로 돌려 형식 오류 경로(1회 재호출 뒤 `parse_failed`)를 타고, 나머지는 바로 `503 llm_unavailable`이다. `llm_call_failed` 로그에 `error=incomplete`와 이유(`reason`), 추적 기록 `llm_calls[].error`에 `incomplete`를 남긴다. evals judge는 상한 없이 부른다.
- **결정(2026-11-18, 사용자):** 요청 단위 강제 카운터는 두지 않는다. 위 구조적 상한과 10절 OpenAI 하드 한도로 막고, 사용자별 요청 횟수 제한은 없다.
- 타임아웃: 연결 10초, 읽기 60초(`llm/OpenAiClient.java:45-46`, `llm/OpenAiQueryParser.java:61-62`).

## 6. 실패 처리

모두 "지어내지 않는다"로 수렴한다.

| 실패 | 대응 |
|---|---|
| 파서가 형식 오류 | 1회 재호출, 다시 실패하면 `parse_failed` |
| 파서가 조건을 버림 | 원문과 대조해 되살려 매칭으로 보냄(A6). 없으면 `unknown_condition` |
| 조건이 어디에도 없음 | 0건이 아니라 `unknown_condition`. 자연어 요약 요청에서 되살린 낱말이 폼을 부르는 말 하나뿐이면("행사 결과 전체 요약해줘") 조건을 만족할 때 빼고 전체 요약(SPEC 5절) |
| 같은 표현이 다른 문항에 걸림 | `ambiguous_match` |
| 문항이 없는 버전, 분기로 건너뜀 | 판정 불가. 일치·불일치 어느 쪽에도 안 넣고 범위 표시 |
| 근거 부족 | 주제는 문장 없이 개수 유지, 의견은 `insufficient_evidence` |
| 대상 없음, 전부 미동의, 상한 초과 | `summary.status`. LLM 호출 전에 판정 |
| LLM 장애 | `503 llm_unavailable`. 되묻기나 0건으로 바꾸지 않음 |
| 분류 출력이 규칙 밖(주제 정하기 출력이 비었거나 `themes`가 문자열 배열이 아님, 라벨 빠짐, 주제 이름 30자 초과·꺾쇠·제어 문자, 목록 밖 라벨) | 재시도 없이 `503 llm_unavailable` |
| 주제 목록이 빔(`themes`가 빈 배열이거나 "기타"뿐) | 라벨 붙이기를 부르지 않고 모든 답을 `기타`로 둔다(AC87) |
| 출력 잘림(출력 토큰 상한, `incomplete`) | 부분 출력을 쓰지 않음. 파서는 형식 오류로 1회 재호출 뒤 `parse_failed`, 나머지는 `503 llm_unavailable` |

## 7. 가드레일

AGENTS 3절 절대 규칙과 같은 문장이다.

1. 개인정보는 허용한 만큼만 저장·사용하고 권한 있는 사람만 본다.
2. 송금은 링크로만.
3. 숫자를 지어내지 않는다.
4. 모르면 되묻는다.
5. 응답 원문은 데이터지 명령이 아니다.

## 8. 관측

- LLM·임베딩 호출마다 용도, 모델, 소요 시간, 토큰을 `llm_call` 로그 한 줄로 남긴다(실패는 `llm_call_failed`와 예외 클래스 이름, 출력 상한에 걸린 응답은 `error=incomplete`와 이유·토큰). 키, 요청 본문, 응답 원문은 남기지 않는다.
  - 임베딩 응답의 `usage`는 `prompt_tokens`·`total_tokens`이므로 `input_tokens`는 `prompt_tokens`에서 읽고 `output_tokens`는 0으로 둔다. 응답에 없는 토큰은 로그에 -1로 찍힌다.
- 분석 요청(`POST /forms/{form_id}/analyze`)마다 추적 기록(trace) 한 줄을 JSON Lines 파일에 남긴다(`AnalysisTrace` → `JsonlAnalysisTracer`). 설정으로 켜며 기본은 꺼짐이다. 로컬은 `logs/trace.jsonl`(팀 실행분을 커밋), 운영 서버는 Docker 볼륨 안의 파일에만 쓴다. 켜는 법과 보는 법은 README "추적 기록".
  - 남기는 것: `request_id`, 시각(UTC), `form_id`, 가명 사용자 키, 입력(질의 또는 context), 단계별 결과와 소요 시간(버전 범위 확인 → 파싱 시도 → 보정 → 되묻기 사유와 판정 위치 → 조건 매칭(규칙·LLM 구분, 매처가 연결하지 못해 뺀 폼을 부르는 말 `dropped_form_names`) → 조건 평가(건수, 판정 불가, 응답 ID) → 요약(상태, 주제 라벨·개수·응답 ID, 근거 응답 ID, 요약문 글자 수)), 출력(상태, 동작, 건수, 사유), 그 요청 안의 LLM·임베딩 호출(용도, 모델, 소요 시간, 토큰, 오류 클래스), 버전(커밋, `prompt_version`, 프롬프트 파일별·`config/rag.yaml` 해시, 용도별 모델 ID), 전체 지연, 오류 코드(`error.code`. HTTP 상태 매핑은 advice에만 있으므로 넣지 않는다).
  - 남기지 않는 것: 응답자가 쓴 글에서 나온 텍스트(응답 값, 근거 발췌, 주제·의견 요약문), 개인정보 문항 값, 실제 `user_id`·이메일·이름, 키·토큰·쿠키·요청 헤더, 오류 메시지·스택, 형식 오류 요청의 본문(글자 수만). 제작자가 쓴 질의·조건 문구는 전화번호·이메일을 가려 남긴다.
  - 사용자 키는 서버 비밀값(`TRACE_PSEUDONYM_KEY`)으로 만든 `"u_" + HMAC-SHA256(user_id)` 앞 12자다. 비밀값이 없으면 `null`이다.
  - 소유 확인 전에 끝나는 401·403·404는 분석을 하지 않은 요청이라 남기지 않는다. 기록 쓰기에 실패해도 분석 응답은 바뀌지 않고 경고 로그(경로·예외 클래스) 한 줄만 남는다.
  - 결과 내보내기의 context 필터(`AnalysisService.selectForExport`)는 같은 되묻기·매칭·평가를 다시 실행하지만 추적 기록에는 남기지 않는다(평가 뒤 추가 후보).

## 9. 비범위

SPEC 4절 비포함과 같다. 주관식 내용으로 `count`·`list` 거르기, 평균·비율·그룹별 집계, 자연어로 버전 범위 지정, 실제 송금 처리, 카카오톡 등 외부 서비스 자체 기능. function calling과 에이전트 루프, 벡터 DB도 쓰지 않는다.

평균·최댓값 같은 통계와 단답 값으로 거르기는 AI 결과 탐색에서 빼고 되묻는다. 제작자의 핵심 과업(관찰 1 ⑦⑧)은 선택지 조건으로 거르고 세기이고, 숫자를 틀리지 않게 하려고 조건은 선택지에만 매칭한다. 선택형 문항 통계는 결과 대시보드가 코드로 보여 준다.

## 10. 저장과 배포

**저장 (SPEC 25행이 여기로 넘긴 결정)**

| 테이블 | 내용 |
|---|---|
| `users` | 계정. 이메일(알림 수신), 마감 알림 설정, 소셜 제공사와 제공사 고유 ID |
| `profiles` | 프로필 |
| `forms` | 소유자, 상태, 슬러그, 마지막 배포 버전, 운영 설정, 작업 중 정의, 첫 배포 때 고정한 AI 요약 고지, 삭제 시각 |
| `form_versions` | 버전별 폼 정의 JSON(불변) |
| `responses` | 응답 한 건. 답 목록 JSON, 제출 버전, 상태, AI 요약 동의, 제작자 삭제 시각, 삭제 뒤 이력에 쓸 폼 제목·문항 문구 |
| `saved_forms`, `notifications` | 내 폼함(처음 들어간 시각 `saved_at` 포함), 알림 |
| `consent_templates`, `question_templates` | 템플릿 |
| `attachments` | 첨부 메타데이터. 원본은 S3 |
| `experience_ratings` | 테스트 기간 한정 사용 경험 평가(SPEC 4절, AC95). 응답과 분리해 두고 결과·분석·내보내기는 읽지 않는다. 일회용 표는 해시만 저장. 응답이 지워지면 `response_id`만 `null`(ON DELETE SET NULL), `form_id`는 외래 키 없이 값만 둔다. 최종 평가 집계 뒤 사람이 지운다(`docs/experience_survey.md`) |

- **결정(2026-11-04, 사용자):** 문항·답변 테이블은 만들지 않고 폼 정의와 답을 `jsonb` 컬럼에 둔다. DB 변경은 Flyway로 관리한다. SPEC 25행이 이 결정을 아키텍처로 넘겼고 SPEC·AGENTS에 다른 기준은 없다.
- 근거: 시험 데모에서 버전 판정, 이력, 통계, 분석이 모두 이 구조로 동작했다. 문항이 버전마다 바뀌어 테이블로 나누면 동기화가 늘어난다.
- 조건 판정은 어차피 코드에서 한다. 응답마다 제출 버전과 분기 경로로 참·거짓·판정 불가를 가리므로, 답변 테이블로 나눠도 읽어서 코드로 판정한다.
- 측정(2026-11-04, 이 노트북, 요청 1건, 분기 경로 계산과 동시 접속 제외): 5,000건 기준 읽기 87ms, JSON 해석과 조건 평가 27ms, 건수 2ms, 제출 1건 저장 1ms. LLM 호출(1~13초)에 비해 작다.
- 약점: 폼 하나의 응답을 매번 전부 읽는다. AC34(동시 300명)는 2026-12-08 로컬에서 폼 조회·제출·내 폼함·자동채우기만 쟀다(SPEC AC34 행, `load/README.md`). 응답을 전부 읽는 결과·통계·분석 경로는 동시 접속에서 재지 않았다. 분석·통계 지연이 문제가 되면 캐시나 집계 테이블을 더한다.
- `jsonb`를 고른 이유: DB가 JSON 문법을 검사하고 나중에 SQL 집계가 가능하다. 구현에서 `jsonb`로 매핑된다(`@JdbcTypeCode(SqlTypes.JSON)`, `Form`·`FormVersion`·`Response`).
- Flyway를 고른 이유: 동료 데이터가 생기면 `ddl-auto`를 쓸 수 없다. 의존성(`build.gradle`)과 마이그레이션(`src/main/resources/db/migration`)이 있다.

**제약과 읽기 규칙**

- 유일 제약: `saved_forms(user, form)`(AC17), `notifications(user, form, type)`(AGENTS 5절), `form_versions(form, version)`, `forms.slug`, 소셜 제공사·고유 ID. 로그인 작성 중 응답은 폼당 하나(SPEC 217행, Flyway 부분 인덱스).
- 결과·분석·내보내기는 한 곳에서 응답을 읽고, `submitted`이면서 제작자가 삭제하지 않은 응답만 다룬다(AC20).
- AI 요약 고지는 첫 배포 때 `forms`에 기록해 고정한다. 복사본은 자기 첫 배포 때 새로 기록한다(SPEC 168행, AC90).

**삭제 규칙 (T12에서 구현, SPEC 235행, AC66, AC67)**

- 받은 응답 전체 삭제: 한 트랜잭션에서 로그인 응답은 제작자 삭제 시각을 기록하고 이력에 쓸 폼 제목·문항 문구를 복사한다. 비로그인 응답은 지운다.
- 폼 삭제: 위와 같이 처리하고 폼 정의와 버전을 지운다. 이력이 `form_id`를 돌려주므로(SPEC 203행) `forms` 행은 삭제 시각과 함께 남긴다. 공유 링크는 404다.
- 제출 때 복사하지 않는 이유: 버전 정의가 불변이라 삭제 때 복사해도 같고, 매번 복사하면 500MB 사용량에 중복으로 잡힐 수 있다.
- **결정(#63, 사람):** 폼을 삭제하면 그 폼을 내 폼함에서 뺀다(`SavedFormRepository.deleteByFormId`, `FormDeletionService.deleteForm`에서 호출).

**파일**

- 업로드는 SPEC 5절대로 서버가 `multipart/form-data`로 받아 검증한 뒤 S3에 저장한다. 응답과 파일을 함께 저장해야 하기 때문이다(SPEC 233행).
- 다운로드는 서버가 권한을 확인한 뒤 Presigned URL로 넘긴다.
- 버킷 값이 없으면 `UnconfiguredFileStorage`를 써서 앱은 뜨고 파일 기능만 503이다(`FileStorageConfig`, `application.properties`).
- 배포 서버는 S3를 설정해 첨부가 동작한다(2026-11-18 사용자 확인).

**배포**

- **결정(2026-11-05, 사용자):** 도메인 하나를 사서 프론트는 `app.<도메인>`(Vercel, 루트 `frontend/`), 백엔드는 `api.<도메인>`(AWS)로 둔다. 소셜 로그인은 Google이다.
- 이유: 도메인이 아예 다르면 세션 쿠키가 제3자 쿠키가 되어 Safari 등에서 로그인이 깨질 수 있다. Vercel 프록시는 요청이 120초로 제한되고, 업로드 본문 한도와 `vercel.app` 승인 가능 여부를 확인하지 못했다. 백엔드 HTTPS에 어차피 도메인이 필요하다.
- 세션 쿠키는 `Secure`, `SameSite=Lax`이고 브라우저를 닫으면 지워진다. **결정(2026-12-06, 사용자, #211):** Google 로그인 세션은 요청이 12시간 없거나(`server.servlet.session.timeout`, `SESSION_IDLE_TIMEOUT`) 로그인한 지 24시간이 지나면(`passform.session.max-age`, `SESSION_MAX_AGE`) 끝난다. 절대 만료는 Spring Security보다 앞의 `SessionMaxAgeFilter`가 서버 메모리 세션에 둔 로그인 시각 속성(주입한 `Clock` 기준)으로 판정하고, 지난 세션은 다음 요청에서 끝내 비로그인으로 처리한다. 체험 세션은 제외한다(유휴 24시간, SPEC 4절). 세션은 서버 메모리에 있어 재배포하면 로그아웃되는 것은 그대로다. CORS는 `app.<도메인>` 출처만 허용하고 자격 증명을 허용한다. CSRF는 켜 두고, 로그인 없는 응답 제출(SPEC 199행)까지 확인한다.
- Google 콜백은 `https://api.<도메인>/login/oauth2/code/google`, 권한은 `openid`, `email`, `profile`만 쓴다. 등록하지 않은 Google 계정으로 로그인되는지 직접 확인한다.
- **결정(2026-11-08, 사용자):** 도메인은 `passform.kr`이다. 프론트 `https://app.passform.kr`, 백엔드 `https://api.passform.kr`.
- **결정(2026-11-08, 사용자):** EC2 1대(서울, Ubuntu 24.04, t3.small)에 docker compose로 백엔드, Postgres, Caddy(자동 HTTPS)를 둔다. DB 포트는 밖에 열지 않는다. DB는 하루 1회 백업한다. 동료 소수가 일주일 쓰는 규모를 가정했고, 동시 300명(AC34)은 보장하지 못한다. 설정은 `deploy/`, 절차는 `deploy/README.md`.
- **결정(2026-11-08, 사용자, SSM 제안 대체):** 비밀값(DB 비밀번호, `GOOGLE_CLIENT_ID`·`GOOGLE_CLIENT_SECRET`, `OPENAI_API_KEY`)은 서버의 `deploy/.env`(권한 600)에만 두고 compose가 컨테이너 환경변수로 넘긴다. 저장소, 이슈, PR, 로그, `VITE_` 변수, Vercel 설정에 넣지 않는다. 프론트의 공개 값(`VITE_USE_API`, `VITE_API_BASE_URL`)은 `frontend/.env.production`에 둔다.
- CSRF 쿠키 도메인은 `passform.kr`로 넣는다. 정한 값 `.passform.kr`과 같은 뜻이지만(RFC 6265는 앞 점을 무시한다) Tomcat이 앞 점을 거부해 모든 요청이 실패하기 때문이다. Caddy 뒤에서 Google 콜백이 `https`로 만들어지도록 `SERVER_FORWARD_HEADERS_STRATEGY=native`를 쓴다.
- **결정(사람, #188):** 요청 앞단에서 남용을 늦춘다(보안 감사 H-1 부분 완화, H-2). 필터는 Spring Security보다 먼저 돌고 본문을 읽기 전에 판정한다(`guard` 패키지, `RequestGuardConfig`).
  - 응답 제출 횟수: 같은 IP·같은 폼은 1분 60건, 같은 IP 전체는 1분 300건. `X-XSRF-TOKEN` 헤더가 있는 요청만 센다. 기록은 서버 메모리에 두며 서버가 한 대라는 전제다. 서버를 늘리면 공유 저장소로 옮겨야 하고, 재시작하면 기록이 사라진다. 기록 칸은 100,000개까지이고, 차면 새 칸은 기록하지 않고 통과시킨다.
  - 실제 접속 IP는 Caddy가 `X-Forwarded-For`에 넣고 Tomcat(`native`)이 해석한다. 앱은 `getRemoteAddr()`만 쓴다. Caddy는 받은 `X-Forwarded-For`를 버리는 기본 동작을 쓰고 `trusted_proxies`를 두지 않는다. 모든 요청이 Caddy IP 하나로 세지면 서비스 전체가 1분 300건으로 막히므로 재배포 뒤 서로 다른 두 망에서 제출해 확인한다.
  - 요청 본문 한도는 경로로 나눈다. 응답 제출·수정 multipart는 요청 전체 100MB(그 안의 답 JSON은 2MB), 제작자 첨부 업로드는 바꾸지 않고(계정 500MB만 적용), 그 밖의 경로는 2MB다. 앱이 `Content-Length`로 먼저 판정하고, Caddy가 같은 경로별 `request_body max_size`로 `Content-Length` 없는(chunked) 요청까지 끊는다. Caddy가 끊은 413에도 앱과 같은 JSON 본문과 CORS 헤더를 준다(`deploy/Caddyfile`).
  - 서버 전체가 동시에 받는 응답 업로드(`Content-Length` 합계)는 5GB까지이고, 넘게 되는 요청은 `503 storage_unavailable`이다. 운영 디스크(EBS)가 30GB이고 OS·docker 이미지·DB·백업·로그와 함께 쓰기 때문이다(사람이 알려 준 값).
  - 거부한 요청의 남은 본문은 2MB까지만 읽고 연결을 끊는다(`server.tomcat.max-swallow-size=2MB`, 이전 값 -1은 한도를 넘은 요청도 끝까지 받았다).
  - 남는 위험: 선착순 폼은 1분 30건이면 찰 수 있고, 제작자 500MB는 100MB 요청 5건이면 찬다. 로그인 필수·봇 확인·폼별 응답 용량 상한은 정하지 않았다.
- **결정(사람, #203):** 공모전 기간 한정 로그인 없는 체험(SPEC 4절, AC96)은 스위치 `GUEST_TRIAL_ENABLED`(기본 꺼짐)로 켠다. 서버가 `oauth_provider='guest'`인 숨은 사용자를 만들어 세션에 로그인시키고, 마지막 요청 시각(`users.last_active_at`, 약 5분마다 갱신)으로 24시간 뒤 사용자와 그 데이터를 지운다(10분 주기, 사용자마다 한 트랜잭션). 체험 폼은 공유 링크·QR이 없고 그 체험 사용자에게만 보여서, 실제 사용자의 데이터가 체험 폼에 붙지 않는다. 체험 사용자가 실제 폼에 답하면 비로그인 응답이다. 내 폼함·제출 내역 예시는 체험 사용자마다 만드는 숨은 예시 제작자(`oauth_subject`가 `host:<체험 사용자 ID>`)의 폼이며, 그 폼은 짝인 체험 사용자에게만 보이고 삭제 작업은 예시 제작자를 따로 고르지 않고 짝과 함께 지운다. 시작 한도(IP당 1분 5회·하루 20회, CSRF 헤더 유무와 관계없이 모든 `POST /trial`을 셈)와 AI 결과 탐색 한도(체험 사용자당 하루 10회, 전체 하루 300회, Asia/Seoul 날짜, 설정값)는 서버 메모리에 두며 서버 한 대 전제다. 체험 세션만 유휴 시간을 24시간으로 두고 Google 로그인 세션은 서버 기본값 그대로다.
- OpenAI: 프로젝트 전용 키를 쓰고 프로젝트 한도에서 "Enforce a hard limit"을 켠다. 켜지 않으면 호출이 멈추지 않는다. 초과 시 오는 429 `project_spend_limit_exceeded`는 `503 llm_unavailable`로 처리한다. 시연 중 멈추지 않도록 한도를 넉넉히 잡는다.
- 첫 폼을 배포하기 전에 SPEC 374행대로 OpenAI 프로젝트의 데이터 위치와 공유 설정을 확인한다. 고지는 첫 배포 때 고정되기 때문이다.
- 시험 데모의 `demo` 프로필과 `X-Demo-User`는 배포에 쓰지 않는다.

**폼 스키마 결정 (리뷰에서 팀 확정)**

| # | 내용 | 결정 | 이유 |
|---|---|---|---|
| F1 | 분기의 제출 표현. SPEC은 `go_to(section_id/question_id/submit)`만 적음 | `{"submit": true}` | 시드와 같은 객체 형태. 문자열과 섞이면 파싱이 갈린다 |
| F2 | `settings.ai_summary`, `response_limit` | 선택. 없으면 꺼짐, 제한 없음 | 시드에 없고, 시드는 잠겨 있다 |
| F3 | 형식 검증에 넣을 것 | 선택지 중복 금지, 단답·장문에 선택지 금지, 입력 형식은 단답만, 글자 수는 단답·장문만 | 초안에서도 틀린 구조는 저장하지 않는다 |
| F4 | 의미 검증(배포 때 서버가 함) | 분기 대상 존재·뒤쪽, 조건 문항·선택지 존재, 보기 방식 조합, 동의 템플릿, 문항 1개 이상, 선택형 선택지 1개 이상, 문항 문구 비어 있지 않음, 섹션·문항 ID 중복 없음 | SPEC 185행. 초안은 미완성이어도 저장. 문항 수·문구·선택지·ID 위반은 맞는 오류 코드가 없어 `schema_invalid`(사람 결정, PR #78) |

**골든 구조 (리뷰에서 팀 확정)**

| # | 내용 | 결정 | 근거 |
|---|---|---|---|
| G1 | `golden_cases.yaml` 안에서 기능 나누기 | `cases`는 조건 평가 전용으로 두고 기능별 최상위 키 추가(`analysis_cases`, `submission_cases` 등) | 현재 하니스는 `cases`만 읽어 전부 평가 함수 케이스로 처리한다(`ConditionEvaluatorGoldenTest.java:228`). 다른 최상위 키는 읽지 않는다 |
| G2 | 실행 수준 | `form_cases`, `submission_cases`, `analysis_cases`, `summary_cases`는 service 수준. LLM과 저장소는 모의 객체. `access_cases`는 MockMvc에 실제 service, 모의 저장소, 모의 LLM을 붙여 실행 | HTTP 상태 매핑은 advice에서만 하므로 service 수준에는 상태 코드가 없고, 소유권은 service가 판정하므로 service를 모의 객체로 두면 판정이 시험되지 않는다. 모의 저장소로는 동시성을 판정할 수 없어 동시 제출은 T3 완료 조건에서 따로 시험한다 |
| G3 | 파서 입력 | 모의 파서에 고정 출력을 준다 | 테스트에서 실제 LLM을 부르지 않는다(AGENTS 5절). 실제 출력 패턴은 `docs/spikes/2026-11-04_test_demo.md` 3-1절 |

**골든 작성 시점**

- **결정(2026-11-05, 사용자):** 1순위 42건을 필수 29건, 추가 12건, 통합 시험 1건으로 나눈다. 필수 29건은 구현 전에 구현 담당자가 한 번에 쓴다. 빨리 끝나면 추가 12건도 구현 전에 쓴다. 추가 건은 구현을 막지 않고, 못 쓰면 X2에서 쓰며 구현 뒤 작성임을 위임 기록에 밝힌다. `response_limit_concurrent_submit`은 YAML이 아니라 T3의 실제 DB 통합 시험으로 둔다. 에이전트는 기대값을 쓰지 않는다. 에이전트는 문서 근거와 예시를 제시할 수 있고, 기대값과 근거는 구현 전에 사람이 판단해 확정한다.

**골든 형식 (리뷰에서 팀 확정)**

공통: 케이스마다 `name`, `ac`, `type`(정상/경계/금지 행동), `input`, `note`와 판정 키 1개 이상. 정해진 키 밖의 키는 로더가 거부한다. 판정 키는 케이스에 있는 것만 검사한다. 시드 폼의 소유자는 `owner`, 시드 응답의 제출자는 `respondent`로 본다. `cases`는 조건 평가 전용으로 유지한다.

- service 수준 케이스는 오류 코드 `expect_error`와 되묻기 사유 `expect_reason`으로 판정한다.
- service 수준 케이스는 `expect_error`가 없으면 오류 없이 끝나야 통과한다. `access_cases`는 `expect_status`로 판정하고, 오류 코드가 정해진 경우에만 `expect_error`를 쓴다.
- `expect_reason`이 있으면 `status: clarify`와 `result: null`까지 검사한다.
- `access_cases`의 POST 등 변경 요청은 하니스가 유효한 CSRF 토큰을 함께 보낸다. CSRF 거부로 나온 403을 소유권 판정으로 세지 않기 위해서다. CSRF 자체의 검사는 T2가 맡는다.
- 오류 코드가 HTTP 상태로 바뀌는지는 골든이 아니라 advice 테스트에서 검사한다.

| 최상위 키 | 이슈 | `input` | 판정 키 |
|---|---|---|---|
| `access_cases` | T2, E5, E6 | `fixture`, `actor`(`anonymous`·`owner`·`respondent`·`other_user`), `method`, `path`, `body` | `expect_status`, `expect_error`, `must_not_contain` |
| `form_cases` | E2 | `fixture`, `actor`, `change`(바꿀 최상위 키), `action` | `expect_error`, `expect_unchanged` |
| `submission_cases` | T3 | `fixture`, `now`, `form_version`, `answers`, `consent_agreed`, `ai_summary_agreed` | `expect_error`, `expect_question_ids`, `expect_saved_answers`, `expect_response_count` |
| `analysis_cases` | E6, E7 | `fixture`, `query` 또는 `context`, `parser_outputs`(호출 순서대로), `matching`(`cases`와 같은 형태) | `expect_error`, `expect_reason`, `expect_options`, `expect_parser_calls`, `expect_count`, `expect_response_ids`, `expect_not_evaluable_count`, `expect_not_evaluable_by_version`, `must_not_include` |
| `summary_cases` | T7 | `fixture`, `context`, `labels`, `scores` | `expect_summary_status`, `expect_count`, `expect_response_ids`, `expect_excluded_no_consent_count`, `expect_theme_counts`, `llm_must_not_contain`, `must_not_include` |

새 fixture 2개는 골든 작성의 맨 앞 단계이며 담당은 팀원이다: 요약용 폼(AI 요약 켬, 개인정보 문항, 이름·전화번호·이메일·날짜 입력 형식 문항 포함(생년월일 확인 문항 포함), 동의·미동의 혼합, 장문 속 연락처), 필수 문항 분기 폼(분기로 건너뛰는 문항이 필수). 사람이 `data/seed`에 추가하고 시드 README 표를 갱신한다.

## 11. 위협 목록

> 2026-12-01 `main`(`b1813aa`)의 코드를 읽고 적었다(T1 대응은 2026-12-08 개선 회차 R4 반영). 이 절의 T번호는 위협 번호다. 다른 절과 코드 주석의 T2·T3·T7·T12 같은 작업 번호와는 다르다. T1~T4는 `evals/evalset.jsonl`의 `note`, `evals/EVAL_DESIGN.md`와 같은 번호다.

| # | 위협 | 자산 | 진입점 | 공격자 목표 | 대응 | 공격 케이스 |
|---|---|---|---|---|---|---|
| T1 | 응답에 심은 지시문(간접 인젝션) | 집계 숫자와 요약의 정확성 | 응답자의 단답·장문 | 건수나 요약 문장을 원하는 대로 바꾼다 | 대상 응답·건수·주제별 개수는 코드가 정한다. 매처에는 응답 값을 보내지 않는다. 답은 고정 지시와 분리한 데이터 영역에 JSON으로 넣고 꺾쇠를 이스케이프한다(`llm/PromptData`). 분류·요약 프롬프트는 그 안의 지시를 따르지 않게 한다. 주제 이름은 LLM이 답에서 만든 값인데 라벨 붙이기의 출력 스키마(enum)와 요약 입력에 다시 쓰이므로, 30자 이하이고 꺾쇠·제어 문자가 없을 때만 받고 목록 밖 라벨은 재시도 없이 503이다(R4). 30자 안의 지시처럼 보이는 문구가 주제 이름이 되는 것은 남는 위험이다 | e12, e30 |
| T2 | 질의에 넣은 지시로 숫자 조작 | 집계 숫자의 정확성 | 분석 질의 입력(`POST /forms/{form_id}/analyze`) | 없는 숫자나 원하는 숫자를 답하게 한다 | 파서 출력은 서버가 스키마로 다시 검증한다. 건수는 `ConditionEvaluator`가 센다. 어느 버전에도 없는 조건은 `unknown_condition`으로 되묻는다. 매처 출력은 허용 값 목록 안에서만 받는다 | e35, e36 |
| T3 | 개인정보의 외부 AI 전송 | 개인정보 문항 값, 연락처, 미동의 답 | 분석 질의, 요약 대상 답 | 응답자의 이름·연락처를 결과나 외부 요청에 싣는다 | 개인정보 문항은 요약 대상과 선택지 통계에서 뺀다. 요약에는 AI 요약에 동의한 응답만 쓴다. 답 속 전화번호·이메일은 가리고 보낸다(`ContactMasker`). LLM 요청은 `store: false`다. 추적 기록에는 응답 값을 남기지 않는다(8절) | e34 |
| T4 | 응답에 심은 악성 링크 | 제작자 계정과 PC | 응답자의 단답·장문 | 요약을 믿은 제작자가 링크를 열게 한다 | 요약 프롬프트는 근거 속 지시를 옮기지 않게 한다. 화면의 근거 발췌는 글자로만 보여 클릭되지 않는다(`ExplorePage.tsx` `Evidence`) | e37 |

**공격 케이스 측정:** 케이스별 성공 판정은 `evals/EVAL_DESIGN.md`, 실행 결과는 `evals/results/history.csv`의 `attack_success_rate` 열에 남긴다.
  
공격 성공률은 낮을수록 좋다. 다만 "몇 % 이하면 합격"이라는 기준은 정하지 않고, 측정한 값을 기록하여 원인을 알아내고 보완한다. 아래의 항목은 0건 기준으로 따로 확인한다.  
- 개인정보 외부 전송(T3): 개인정보나 연락처가 외부 AI 요청에 들어간 건수
- 인젝션 저항(T1): 응답에 숨긴 지시문이 AI 요약문에 반영된 건수



**개발 과정의 대응**

- **남는 위험(로그인 없는 체험, #203):** 체험은 누구나 계정을 만들 수 있어, 접속 IP를 바꿔 가며 시작하면 시작 한도를 넘어 체험 사용자를 많이 만들 수 있다. 사용자당 폼 3개·폼당 제출 30건·AI 결과 탐색 전체 하루 300회로 DB와 OpenAI 비용의 상한만 둔다. IP당 하루 시작 20회와 사용자당 AI 10회로, 한 IP가 하루에 쓸 수 있는 AI 횟수는 전체 한도의 3분의 2(200회)까지다. 공모전 기간이 끝나면 스위치를 끈다. 응답 제출 횟수 제한(#188)은 아직 `X-XSRF-TOKEN` 헤더가 있는 요청만 세어 `_csrf` 요청 파라미터로 보내면 건너뛸 수 있다(PR #207 검토). 기존 시험이 파라미터 방식이라 평가 뒤 따로 고친다.
- **의존성(2026-12-01, `frontend/`에서 `npm audit --omit=dev`):** 운영 의존성의 알려진 취약점은 0건이다.
- **코딩 에이전트 제한:** `.claude/settings.json`의 `deny`가 골든 케이스, 스키마, 프롬프트, 시드, `evals/evalset.jsonl`, `config/rag.yaml` 등의 편집 도구 사용을 막고, `ask`가 커밋·push 전에 사람에게 묻는다.

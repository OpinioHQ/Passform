# 위임 기록: 테스트 기간 사용 경험 평가 (#161, PR #162)

사후 정리다. 머지 뒤인 2026-12-07에 PR 본문·리뷰·커밋·이슈 본문과 발행한 위임 프롬프트를 읽고 정리했다. 작업 기간은 2026-11-24~11-25다(한국 시간).

작성: 위임 프롬프트와 이어서 보낸 지시 2개는 프롬프트 세션이 초안을 쓰고 사람이 검토해 발행했다. 이 기록은 작업 세션이 위 자료와 프롬프트 세션의 대조 메모(공개하지 않는 로컬 기록)를 읽고 정리했고, 사람이 검토한다. 2026-12-07.

## 위임 범위

최종 평가 지표 "폼 작성 경험 긍정 평가율"(PROBLEM 5절)을 재려고, 테스트 기간에만 제출 완료 화면에서 선택형 평가를 받는다. 같은 PR에서 로그인 응답자의 완료 화면에 "제출 내역에서 보기" 버튼을 넣었다. 정본은 SPEC 4절(57~61행), 5절 제출 API 줄, "사용 경험 평가 (테스트 기간 한정)" 절과 AC95(지금 main 599·601행, AC 표 709행)다.

- 서버: Flyway V4 `experience_ratings` 표, 설정 `EXPERIENCE_SURVEY_ENABLED`(기본 꺼짐), 제출 201의 `experience_token`, 저장 API `POST /forms/{form_id}/responses/{response_id}/experience`
- 화면: 완료 패널의 두 문항("(선택)"), "평가 보내기"·"건너뛰기", "제출 내역에서 보기"
- 문서: SPEC(AC95 절과 표 줄), PROBLEM 113행 척도, README, ARCHITECTURE 10절, deploy, 처리방침, 새 문서 `docs/experience_survey.md`(켜기·끄기, 제외 기준, 집계·삭제 SQL)

## 사람 결정

작업 전(2026-11-24) 객관식으로 정한 것과 작업 중 멈춤에서 정한 것이다.

| 질문 | 답 |
|---|---|
| 켜고 끄기 | 서버 환경변수 하나, 기본 꺼짐. 꺼지면 화면에 안 보이고 서버도 저장을 거부한다 |
| 대상 | 새 응답 제출에 성공한 사람(로그인·비로그인). 제출 후 수정·미리보기·가짜 데이터 모드에는 없다 |
| 본인 확인 | 응답 전용 일회용 표. 서버는 해시만 저장한다. 발급에 실패해도 제출은 성공 |
| 응답이 지워지면 | 평가는 연결만 끊고 보관한다. 긍정 평가율에서는 뺀다 |
| 보관과 화면 | 최종 평가 집계 뒤 사람이 지운다(처리방침에 적음). 화면은 "(선택)"과 건너뛰기만 |
| 집계 | 관리자 기능 없이 SQL 문서와 제외 목록. 실제 ID는 저장소에 적지 않는다 |
| 판정 위치 | SPEC에 AC95, 일반 시험(골든 아님). AC 문장은 사람이 승인한다 |
| 척도 | 작성 용이성 4단계(매우 어려움·어려움·쉬움·매우 쉬움). 목표(유효 평가 10건 이상, 쉬움·매우 쉬움 90% 이상)는 그대로. 바꾼 이유: "테스트 때 '보통'의 기준을 응답자가 헷갈려할 수 있어, '쉬움'·'어려움'이 분명하도록 팀원 합의 하에 측정 시작 전에 4단계로 바꿨다." |
| 문구 승인(1회차 멈춤) | 승인안 그대로. 집계 문서의 백업 보관 기간만 처리방침 5절과 맞춰 8일 |
| 처리방침 시행일 | 2026-11-25. 변경 이력 날짜도 같게 |
| 처리방침 3절 "(어느 제출에 대한 평가인지 함께 저장)" | 남긴다 |

승인한 기존 시험 변경(사람 승인 2026-11-24):

| 시험 | 바꾼 값 |
|---|---|
| `ApiExceptionHandlerTest`의 EXPECTED 표 | 세 줄 추가: `INVALID_EXPERIENCE → 400`, `ALREADY_RATED → 409`, `SURVEY_CLOSED → 409`. 기존 줄·단언문은 그대로 |
| `SchemaStartupTest`의 `Flyway가_아키텍처_10절의_테이블을_모두_만든다` | 표 목록 끝에 `"experience_ratings"`, 마지막 버전 기대값 `"3"` → `"4"`. 마이그레이션을 더할 때마다 고치는 시험이다(V2 #40·V3 #58 선례) |

## 검증 루프

| 회차 | 무엇을 했나 | 결과 | 다음 회차에서 고친 이유 |
|---|---|---|---|
| 1 | 이슈 #161을 만들고, 구현 전에 SPEC·PROBLEM·README·처리방침에 쓸 문장과 집계 문서 목차를 보고하고 멈춤 | 바뀐 파일 0. 프롬프트 세션 대조: 사람 결정과 맞음. 고칠 것 1건: 집계 문서 목차의 "백업 7일 뒤 사라짐"이 처리방침 5절(8일)과 다름. 새 중단 1건: `ApiExceptionHandlerTest`가 `ErrorCode`의 모든 값을 표로 요구해, 새 오류 코드 3개를 넣으면 깨짐 | 숫자를 처리방침과 맞춘다. 기존 시험을 바꿔야만 통과하므로 사람 승인을 받는다 → 이어서 보낸 지시 1 |
| 2 | 지시 1대로 구현(V4·서버 → 화면 → 문서). 그사이 main에 #160이 머지돼 SPEC 행 번호를 내용으로 다시 찾음 | 백엔드 941건 중 `SchemaStartupTest` 1건 실패(표 10개·마지막 버전 "3"을 기대, V4로 11개·"4") | 마이그레이션을 더하면 고치는 시험이고 선례가 있다. 사람 승인 → 이어서 보낸 지시 2 |
| 3 | 지시 2대로 두 곳만 고치고 다시 빌드. 사람 화면 확인 | 941건 실패·오류·건너뜀 0. PR 본문은 로컬 화면 확인을 "사람 통과"로 적었다(아래 수용 판단) | — |
| 4 | 커밋 7개, PR | CI(`build`, `frontend`, Vercel) 성공. 프롬프트 세션 대조: 기존 시험 변경은 승인한 다섯 줄뿐, 판정 기준 파일 변경 없음, SPEC CR=LF 687, "### 캡디 추가 개발" 앞 줄 수 그대로 | — |
| 5 | 팀원 PR 댓글: 처리방침 7절 "평가를 보낸 폼과 대략의 시각을 알려 주시면 찾아 지웁니다"는 지킬 수 없다 | 평가 표에는 사용자 ID가 없어, 비로그인 제출·연결이 끊긴 평가·같은 시각의 여러 평가는 본인 것으로 특정할 수 없다. 추측으로 지우면 남의 평가를 지울 수 있다 | 할 수 있는 것만 약속해야 처리방침과 실제 처리가 맞는다 |
| 6 | 반영 `cca3133`: 7절을 확인할 수 있는 경우와 없는 경우로 나눔. 팀원 제안의 "응답이 이미 지워진"은 "제출을 취소한"으로 좁힘(제작자가 지운 로그인 응답은 행이 남아 연결이 유지됨). 집계 문서에 개별 삭제 SQL | CI 성공. PR에 반영 답글 | — |
| 7 | 팀원 승인, 머지(2026-11-24 15:38Z) | — | — |

외부 검토(Codex) 기록은 없다.

## 지시와 다르게 한 것

| 내용 | 이유나 결과 |
|---|---|
| 기존 시험 두 파일을 고침 | 프롬프트는 기존 시험 변경을 금지했다. 두 번 멈춰 사람 승인을 받은 범위만 고쳤다(사람 결정 표) |
| 처리방침 7절 삭제 요청 문구가 승인안과 달라짐 | 팀원 리뷰 반영(5·6회차) |
| 프롬프트 예시의 "평가 화면" 커밋과 "제출 내역 바로가기" 커밋을 하나(`bd6b0e3`)로 합침 | 이유 기록 없음 |

## 결함 주입

기록 없음. 위임 프롬프트에 결함 주입 단계가 없었고, PR 본문에도 없다.

## 시험

- `./gradlew cleanTest build`: 결과 XML 70개 합계 941건, 실패·오류·건너뜀 0(PR 본문). 골든 건수와 커버리지 숫자는 PR 본문에 없다.
- 새 시험(PR 본문)
  - `ExperienceSurveyApiTest` 9건(설정 켬, 실제 Postgres): 표 발급·해시만 저장, 발급 실패에도 201, 저장 201·두 번째 409, 틀린 표·없는 응답·다른 폼 404, 400 세 경우와 1000자 경계, 응답자 취소·제작자 전체 삭제 뒤 행이 남고 `response_id`가 null, 결과·응답 목록·CSV·저장 공간 불변, SQL 직접 삭제 가능
  - `ExperienceSurveyRealServerTest` 4건(설정 끔, 실제 HTTP): CSRF가 맞으면 보안 필터를 지나 409 `survey_closed`, CSRF가 없거나 다르면 403, 같은 경로 GET 401, 201에 `experience_token: null`
  - `ResponsePage.experience.test.tsx` 8건
- 프론트: lint·typecheck·build 통과. `npm test -- --maxWorkers=2 --minWorkers=1` 511/511. 그냥 `npm test`는 실행마다 달랐다: 이 브랜치 511/511 통과 1회·5건 실패 1회, main(`8633a72`) 503/503 통과 1회·5건 실패 1회. 실패는 모두 5초 시간 초과였다(PR 본문).
- 작업 세션이 DB에서 해시만 저장된 것과 응답 삭제 뒤 `response_id`가 null이 되는 것을 확인했다(트랜잭션 안에서 확인 후 되돌림, PR 본문).

## 측정

기록 없음. 측정 단계가 없는 작업이다. 실제 평가 집계 값은 운영 데이터라 이 기록에 싣지 않는다.

## 알려진 한계·미룸

- 건너뛴 평가를 다시 띄우는 길과 관리자 화면은 없다(이슈의 "하지 않는 것").
- 비로그인으로 제출했거나 제출을 취소한 응답의 평가는 본인 것인지 확인할 수 없어 개별로 지우지 못하고, 최종 평가 집계 뒤 모든 평가와 함께 지운다(처리방침 7절).
- 집계 문서의 삭제 SQL은 BEGIN·DELETE·COMMIT이 한 블록에 붙어 있어, 한꺼번에 붙여 넣으면 건수를 확인하기 전에 COMMIT된다. 본문에 "한 단계씩" 안내가 있어 머지를 막지 않았다(프롬프트 세션 메모).
- 배포 뒤 할 일은 사람 몫이다: 재배포로 V4 적용, 설정은 꺼진 채 시작, 켜기 전에 제외 목록 확정, 켠 시각·끈 시각을 집계 문서에 기록(PR 본문).

## 수용 판단

- **판정:** 수용.
- **근거:** 기존 시험 변경 두 곳은 작업이 멈춘 뒤 사람이 승인한 범위만 고쳤고, 문구는 사람이 승인한 대로 썼다. 팀원 리뷰 지적을 반영한 뒤 팀원이 승인하고 머지했다. CI가 성공했다.
- **사람 화면 확인:** PR 본문(작업 세션이 씀)은 로컬 화면 확인을 "사람 통과"로 적었다 — 비로그인 제출 뒤 두 문항·4단계·버튼, 보내기·건너뛰기, 로그인 제출의 "제출 내역에서 보기", 결과 화면 응답 수 불변, 설정을 끄면 설문 없음. 프롬프트 세션 메모에는 사람 확인 결과가 따로 남아 있지 않다.

## 원본 프롬프트

공개하지 않는 로컬 파일을 가리키는 줄이 없어 뺀 줄은 없다. 리뷰어 안내 문구 속 팀원 이름 한 곳을 "팀원"으로 바꿨다. 나머지는 실제로 붙여 넣은 그대로다.

`````text
이번 작업은 Passform에 "테스트 기간 한정 사용 경험 평가"를 넣는 PR 하나다(서버·화면·문서 함께). 같은 PR에서 로그인 응답자의 제출 완료 화면에 "제출 내역에서 보기" 버튼도 넣는다. 나는 ye-nni, 리뷰어는 Psoyeon1117, 셸은 Windows PowerShell 5.1. 서브에이전트는 쓰지 않는다. 목적: 최종 평가 지표 "폼 작성 경험 긍정 평가율"(docs/PROBLEM.md 112~115행)을 재기 위한 것이다.

# 무엇을 만드나 (사람 결정 11/24 — 바꾸려면 멈추고 묻는다)
- 켜기·끄기: 서버 환경변수 EXPERIENCE_SURVEY_ENABLED(설정 키 passform.experience-survey.enabled, 기본 false) 하나. 꺼져 있으면 화면에 설문이 안 보이고 서버도 평가 저장을 거부한다. 켜고 끄는 것은 서버 deploy/.env를 바꾸고 app 컨테이너를 다시 띄우는 사람의 일이다.
- 대상: 새 응답 제출에 성공한 사람(로그인·비로그인 모두). 제출 후 수정(PATCH)에는 보이지 않는다(지금도 완료 화면이 없음). 미리보기·가짜 데이터 모드에도 없다.
- 본인 확인: 설정이 켜져 있으면 제출 성공 응답(201)에 그 응답 전용 일회용 표 experience_token(추측할 수 없는 무작위 값)을 함께 준다. 꺼져 있으면 null. 서버는 표 원문이 아니라 해시만 저장하고, 평가 저장 때 그 응답의 해시와 비교한다. 표는 제출 처리(트랜잭션)가 끝난 뒤 따로 만들고, 만들다 실패하면 로그만 남기고 표 없이 201을 그대로 준다(제출은 성공, 설문만 안 보임). 제출 실패(4xx)에는 표를 만들지 않는다.
- 문항 2개, 모두 선택: "이번 폼을 작성하는 과정은 얼마나 쉬웠나요?" **4단계** 매우 어려움·어려움·쉬움·매우 쉬움(값 very_hard·hard·easy·very_easy) / "어떤 점을 개선하면 좋을까요?" 자유 서술(최대 1000자). 지금 SPEC 60행과 PROBLEM 113행은 "보통"이 든 5단계다 — 사람 결정(11/24)으로 4단계로 바꾼다(아래 "고칠 문서"). 목표(유효 평가 10건 이상, 쉬움·매우 쉬움 90% 이상)는 그대로다. 두 문항이 모두 비면 화면은 보내지 않고, 서버는 400으로 거부한다.
- 저장 API: POST /forms/{form_id}/responses/{response_id}/experience, 공개(비로그인 가능, CSRF는 켠 채), 입력 {token, ease?, improvement?}. 출력 201 / 400 {error: "invalid_experience"}(값 범위·길이·둘 다 비어 있음) / 404(없는 응답, 다른 폼의 응답, 표가 틀림 — 셋을 구분해 알려 주지 않는다) / 409 {error: "already_rated"}(이미 평가함) / 409 {error: "survey_closed"}(설정 꺼짐). 제출 1건당 평가 1회.
- 저장: 새 표 experience_ratings(V4). 응답과 분리(SPEC 61행). response_id는 responses를 참조하되 ON DELETE SET NULL과 UNIQUE(응답이 지워지면 연결만 끊고 평가는 남김 — 사람 결정). form_id는 값으로만 두고 외래 키를 걸지 않는다(기존 시험이 delete from forms를 직접 실행한다). 표 해시, 표 만든 시각, 평가 시각, ease, improvement. 제작자의 결과 통계·AI 분석·내보내기·response_count·저장 공간 사용량에 들어가지 않는다. 제작자 화면 어디에도 보이지 않는다.
- 보관: 최종 평가 집계가 끝나면 사람이 지운다(처리방침에 적는다).
- 화면(ResponsePage 제출 완료 패널): 지금처럼 완료 사실(배지·"응답을 제출했어요"·고마움 문장)을 먼저 보이고, 그 아래에 experience_token이 있을 때만 두 문항을 보인다. 문항에는 "(선택)"만 붙이고 안내 문장은 더하지 않는다. 버튼 "평가 보내기"와 "건너뛰기". 보내면 "평가를 보냈어요." 한 줄로 바뀌고, 실패하면 "평가를 보내지 못했어요." 한 줄과 다시 보내기만 둔다(제출 완료 표시는 그대로). 건너뛰면 설문만 사라진다. 다시 띄우는 길은 없다.
- 제출 내역에서 보기(R1): 로그인 응답자(ResponsePage 안 sink?.kind === 'account')이고 201의 response_id를 알 때만, 완료 패널에 "제출 내역에서 보기" 버튼(paths.myResponse(response_id)). "새 응답 작성"은 그대로 둔다.
- 집계: 관리자 기능은 만들지 않는다. 새 문서 docs/experience_survey.md에 (1) 켜기·끄기 절차와 켠 시각·끈 시각을 적는 칸 (2) 제외 기준 — 팀원 두 계정이 제출한 응답, 팀 시험용 폼, 관찰 과제 폼, 시드 데이터(PROBLEM 85·106행) — 과 "실제 ID 목록은 저장소에 적지 않고 켜기 전에 사람이 확정한다" (3) 서버 DB에서 사람이 실행할 집계 SQL: 기간 안에 제출되고 지금 남아 있는(status submitted, creator_deleted_at 없음) 응답에 연결된 평가만, 제외 목록 빼고, 유효 평가 수(ease 있음)·선택지별 건수·쉬움+매우 쉬움 비율·같은 조건의 제출 수 대비 응답률, 10건 미만이면 판정 보류(PROBLEM 112·114행). 제외 목록은 SQL 앞부분의 값 목록으로 받게 한다 (4) 집계가 끝나면 평가 표를 지우는 SQL.

# 읽을 것 (작업 전에, 절 단위로)
- AGENTS.md 전체(자동). 특히 3절 1항, 4절(기존 시험·판정 파일 금지), 5절(계층, 시간은 Clock, 외부 호출, 프론트 규칙, 협업·Flyway 번호 확인).
- docs/SPEC.md: 4절 57~61행, 5절 "응답·내 폼함·알림" 전체(190~236행)와 인증 구분(96행), 6절 "배포·응답·제출 이력" 절과 끝의 AC 표(584~680행). docs/PROBLEM.md 5절 전체(83~126행). README.md 9~15행과 "Github" 절. docs/ARCHITECTURE.md 10절. deploy/README.md 전체, deploy/compose.yml, deploy/.env.example.
- 코드: SubmissionController·ResponseFileController·SubmissionService·SubmissionResult, ResponseChangeService(cancel), FormDeletionService(받은 응답·폼 삭제), domain/response/Response, ResponseRepository, SecurityConfig, ApiExceptionHandler·ErrorCode, application.properties, V1__create_schema.sql. 화면: frontend/src/pages/ResponsePage.tsx(Props, submit 처리 460~560행, ResponseForm), frontend/src/response/DraftGate.tsx, frontend/src/routes/respondentRoutes.tsx(submit), frontend/src/api/client.ts, frontend/src/types/response.ts, frontend/src/routes/paths.ts. frontend/public/privacy.html 전체.
- 시험(바꾸지 않는다, 읽고 피한다): SubmissionServiceTest·SubmissionLockClockTest·tests/java/.../SubmissionGoldenTest(SubmissionService 5개 인자 생성자), SubmissionControllerTest(@WebMvcTest + @Import 목록), PublicPathRealServerTest·CsrfRealServerTest·SecurityConfigTest, delete from responses·forms를 쓰는 DB 시험들(AttachmentApiTest, MultipartRealServerTest, FormApiDatabaseTest, CreatorToolsApiDatabaseTest), ResponsePage.screen.test.tsx·ResponsePage.test.tsx·DraftGate*.test.tsx·respondentRoutes.test.tsx의 제출 완료 부분. 같은 이름이 나오는 곳을 찾아 함께 본다.

# 시작 확인
1. C:\Opinio 본 폴더와 그 브랜치는 건드리지 않는다. C:\Opinio에서 git fetch origin 뒤 git worktree add C:\Opinio\_local\wt-experience-survey -b feat/experience-survey origin/main. 이후 그 폴더에서만 일한다. 폴더나 브랜치가 이미 있으면 멈추고 묻는다.
2. C:\Opinio\.env를 worktree 루트로 복사(백엔드용), frontend\.env.example을 frontend\.env로 복사하고 npm ci. 두 .env는 worktree를 지울 때까지 두고 커밋하지 않는다. .env 값은 출력하지 않는다(키 이름만).
3. git ls-tree origin/main src/main/resources/db/migration 으로 최신 번호가 V3인지 확인한다. 아니면 멈추고 묻는다. 이 프롬프트의 SPEC 행 번호는 main aad8371 기준이다. 그 뒤 다른 PR(예: #160은 SPEC 243행에 한 줄을 더한다)이 머지됐으면 행 번호를 내용("### 캡디 추가 개발", "| AC94 |", "POST /forms/{form_id}/responses")으로 다시 찾고, "579행 앞 줄 수 불변" 규칙도 "### 캡디 추가 개발 앞 줄 수 불변"으로 읽는다.
4. 이슈 1개를 README 이슈 형식으로 만든다: 제목 "[feat] 테스트 기간 사용 경험 평가". 본문에 목적(PROBLEM 112~115행), 사람 결정 요약, 하지 않는 것(관리자 화면, 다시 띄우기)을 짧게. 번호를 보고한다.

# 절대 규칙
- 기존 시험(src/test/, tests/java/, frontend/src/**/*.test.*)과 판정 기준 파일(AGENTS 4절 목록: golden_cases.yaml, data/seed/, 스키마 3개, src/response_analysis/prompts/, config/rag.yaml, evals/…)을 바꾸지 않는다. 기존 시험이 깨지면 시험이 아니라 구현을 고친다. 특히 SubmissionService의 생성자·SubmitCommand·SubmissionResult 모양을 바꾸지 않는다. 새 의존성은 setStorageRules처럼 선택 주입(@Autowired(required = false) 등)으로 넣어, 그 빈이 없는 시험 문맥(@WebMvcTest)에서는 표 없이 지금처럼 동작하게 한다.
- 계층: controller → service → repository/domain(AGENTS 5절). 엔티티를 요청·응답에 직접 쓰지 않는다. 오류 코드의 HTTP 상태 매핑은 advice에서만. 시각은 주입한 Clock으로만.
- 보안: 새 공개 경로는 POST와 그 경로 하나만 연다. 비로그인 GET /forms/{id}/responses/r1 은 계속 401이어야 한다(PublicPathRealServerTest). CSRF는 끄지 않는다. 표 원문을 로그·DB에 남기지 않는다. 다른 응답의 평가 여부·존재를 404/409 차이로 드러내지 않도록 404 조건을 묶는다(이미 평가함 409는 표가 맞을 때만).
- 개인정보: 평가 글은 LLM·임베딩·외부로 보내지 않는다. 제작자에게 보이지 않는다. 데이터 흐름이 바뀌므로 같은 PR에서 frontend/public/privacy.html을 고친다(아래).
- SPEC은 CRLF다. 고친 뒤 CR 수 = LF 수를 바이트로 확인한다. Bash sed로 SPEC·PROBLEM을 고치지 않는다. **SPEC 579행(### 캡디 추가 개발) 앞쪽의 줄 수를 바꾸지 않는다** — 잠긴 판정 파일(golden_cases.yaml, form.schema.json)이 그 앞 줄 번호를 가리킨다. 57~61행과 195행은 같은 줄 안에서 고친다.
- 화면: TypeScript strict, any 금지, API 타입은 백엔드 DTO와 같은 이름. 안내 문장을 늘리지 않는다(위 "무엇을 만드나"에 적은 문구만).
- 커밋: README 형식 "{tag}: 한글 메시지 (#이슈)"(50자 이내, 파일명 금지), 에이전트 이름·생성 문구·Co-Authored-By 없음. git add는 경로를 명시하고 성공과 스테이징 목록(git diff --cached --name-only)을 확인한 뒤 커밋한다. _local/, docs/SPEC_followups.md, .env, frontend/.env는 커밋하지 않는다.

# 고칠 문서 (같은 PR)
- SPEC(사람 승인 뒤에 커밋): 57~61행에서 "구현은 별도 패치로 진행한다"를 지우고 켜기·끄기, 일회용 표, 저장 API(경로·입력·출력), 응답이 지워질 때 연결만 끊음을 같은 줄 안에 적는다. 195행(POST /forms/{form_id}/responses 줄) 201 출력에 experience_token(설정이 켜졌을 때만, 아니면 null)을 같은 줄 안에서 더한다. 579행 앞에 새 절 "### 사용 경험 평가 (테스트 기간 한정)"과 AC95를 둔다(EARS 문형, 테스트 줄 포함). AC 표 AC94 줄 다음에 AC95 줄(시험 위치·구현 상태). AC95 문장은 아래 초안을 출발점으로 세션이 다듬어 사람에게 승인받는다.
  초안(사람 승인 전): "AC95 [이벤트 기반] (테스트 기간 한정): 사용 경험 평가 설정이 켜진 동안 응답자가 새 응답을 제출하면, Passform은 제출 완료 사실을 먼저 보인 뒤 선택형 평가 두 문항을 받는다. 평가는 그 제출의 일회용 표로만 한 번 저장되고, 건너뛰거나 저장에 실패해도 제출은 그대로이며, 응답이 지워지면 연결만 끊긴다. 평가는 결과 통계·AI 분석·내보내기·response_count에 들어가지 않는다." 테스트 줄: 켬/끔에 따른 표 유무, 표 틀림 404, 두 번째 평가 409, 끔 상태 저장 409, 두 문항 모두 빈 값 400, 응답 삭제 뒤 평가 남고 연결 없음, 평가 전후 결과·response_count 불변, 평가 저장 실패에도 완료 화면 유지.
- 4단계 척도(사람 결정 11/24): SPEC 60행과 docs/PROBLEM.md 113행의 "(매우 어려움 / 어려움 / 보통 / 쉬움 / 매우 쉬움)"을 같은 줄 안에서 "(매우 어려움 / 어려움 / 쉬움 / 매우 쉬움)"으로 바꾼다. PROBLEM.md도 CRLF — 줄 수 불변, CR=LF 바이트 확인, Bash sed 금지. PROBLEM의 다른 줄(112·114·115행의 긍정 정의·10건·90%)은 바꾸지 않는다. 바꾼 이유는 PR 본문과 docs/experience_survey.md에 이 문장 그대로 적는다: "테스트 때 '보통'의 기준을 응답자가 헷갈려할 수 있어, '쉬움'·'어려움'이 분명하도록 팀원 합의 하에 측정 시작 전에 4단계로 바꿨다." 다른 사정이나 경위는 덧붙이지 않는다.
- README.md 12행: "(별도 패치 예정)"을 지금 상태로(테스트 기간에만 켬, 집계는 docs/experience_survey.md). 다른 줄은 바꾸지 않는다.
- docs/ARCHITECTURE.md 10절 저장 표에 experience_ratings 한 줄(응답과 분리, 연결은 SET NULL, 테스트 기간 한정).
- deploy/compose.yml app environment에 EXPERIENCE_SURVEY_ENABLED: ${EXPERIENCE_SURVEY_ENABLED:-false}, deploy/.env.example에 설명 주석과 EXPERIENCE_SURVEY_ENABLED=false, deploy/README.md에 켜기·끄기 절차(값 바꾼 뒤 app만 다시 띄우기, 켠·끈 시각을 docs/experience_survey.md에 적기) 짧게. 루트 .env.example에도 주석 처리한 줄.
- frontend/public/privacy.html: 맨 위 시행일, 2절 (가) 목록에 "사용 경험 평가", 3절 표에 한 줄(항목: 작성 용이성 선택·개선 의견 글 / 언제: 테스트 기간에 응답을 제출한 뒤 직접 보낼 때, 선택 / 목적: Passform 개선과 과목 최종 평가 지표 집계 / 보유와 파기: 최종 평가 집계가 끝나면 지움, 응답이 지워져도 평가는 연결만 끊긴 채 남았다가 함께 지움), 7절 권리 표에 평가 지우기(1절 문의처), 10절 변경 이력 한 줄. 처리방침 문구도 사람 승인 대상이다.

# 시험 (새 파일만)
- 서비스·DB: 켬이면 제출 뒤 표 발급·해시만 저장, 끔이면 null / 표 발급 실패해도 제출은 성공(201) / 올바른 표로 저장 201, 틀린 표·없는 응답·다른 폼 응답 404, 두 번째 409 already_rated, 끔 상태 409 survey_closed, 둘 다 빈 값·범위 밖 값·1001자 400 / 응답자 취소·비로그인 응답 전체 삭제 뒤 평가 행이 남고 response_id가 null / 평가 전후 결과 API의 response_count·통계, 내보내기 행 수가 같음(AC95) / 기존 delete from responses·forms 흐름이 새 표 때문에 실패하지 않음. 새 시험은 자기가 만든 평가 행을 스스로 지운다(passform_test 스키마 공유).
- 보안·advice: 비로그인 POST + CSRF 토큰 → 보안 필터 통과, CSRF 없으면 403, 같은 경로 GET은 401 / 새 오류 코드의 HTTP 상태 매핑.
- 화면: 표가 있을 때만 두 문항·"(선택)"·두 버튼, 표가 없으면(기존 시험처럼 onSubmit이 값 없이 끝나면) 지금 완료 화면 그대로 / 보내기 성공·실패 문구, 실패해도 "응답을 제출했어요" 유지 / 건너뛰기 / 둘 다 비면 보내지 않음 / 로그인(sink account)+response_id 있을 때만 "제출 내역에서 보기"가 /me/responses/{id}로 감. onSubmit 타입은 Promise<SubmittedResponse | void>처럼 기존 시험의 Promise<void> 모의 함수가 그대로 맞게 넓힌다.

# 테스트·확인
- docker ps로 opinio-db-1이 떠 있는지 본다. 없으면 C:\Opinio가 아니라 worktree에서 docker compose up -d db(5432가 이미 쓰이면 멈추고 보고). gradle 시험은 실행 중인 DB를 같이 쓰고, 다른 세션과 동시에 시험을 돌리지 않는다.
- .\gradlew.bat cleanTest build(시험·커버리지 포함) 통과. 결과 XML(build/test-results/test)에서 tests·failures·errors·skipped 합계와 새 시험 클래스별 건수를 보고한다.
- frontend: npm run lint, npm run typecheck, npm test, npm test -- --maxWorkers=2 --minWorkers=1, npm run build. 각각 통과/전체.
- git diff --stat origin/main 과 git diff --name-status origin/main 으로 기존 시험·판정 기준 파일이 안 바뀐 것을 보인다. SPEC은 579행 앞 줄 수 불변, CR=LF 바이트 수를 보고한다.
- PR 전에 git fetch 뒤 git merge-tree --write-tree --name-only origin/main HEAD 로 충돌이 없는지, Flyway 최신 번호가 여전히 V3인지 본다(#156 등이 먼저 머지될 수 있다).

# 사람 확인 1 — 문구 승인 (구현을 시작하기 전에 멈춘다)
- SPEC 바꿀 줄(57~61, 195, 새 절·AC95, AC 표 줄)과 PROBLEM 113행의 고친 뒤 문장 전체, privacy.html 바꿀 부분의 고친 뒤 문장, docs/experience_survey.md 목차를 보여 주고 승인받는다. 사람이 고친 문장대로 쓴다.

# 사람 확인 2 — 화면 (구현과 시험이 끝나면 멈춘다)
- 로컬 백엔드를 worktree에서 띄운다: OS 환경변수로 EXPERIENCE_SURVEY_ENABLED=true(필요하면 DB_NAME=passform_e3 — 실행할 때만, .env는 고치지 않는다), .\gradlew.bat bootRun. 8080이 쓰이는 중이거나 bootRun이 Flyway·DB 오류로 실패하면 멈추고 보고한다(flyway clean 금지). 화면은 frontend/.env의 VITE_USE_API=true로 바꿔 npm run dev -- --port 5184(포트가 쓰이면 멈춤).
- 사람이 볼 것(세션은 주소와 순서를 적어 준다):
  1. 로그인해 짧은 폼을 하나 만들어 배포한다(이미 있으면 그것). 시크릿 창(비로그인)으로 공유 링크를 열어 제출 → "응답을 제출했어요" 아래에 두 문항과 "(선택)", 첫 문항의 선택지 4개(매우 어려움·어려움·쉬움·매우 쉬움, "보통" 없음), "평가 보내기"·"건너뛰기"가 보인다. "쉬움"을 고르고 보내면 "평가를 보냈어요."로 바뀐다.
  2. 같은 시크릿 창에서 "새 응답 작성"으로 한 번 더 제출 → "건너뛰기"를 누르면 설문만 사라지고 완료 표시는 남는다.
  3. 로그인한 창에서 그 폼에 제출 → 완료 화면에 "제출 내역에서 보기"가 있고 누르면 방금 제출한 답이 보인다.
  4. 제작자 결과 화면의 "전체 응답 N건"이 제출 수와 같고(평가 수가 더해지지 않음), 어디에도 평가가 보이지 않는다.
  5. 백엔드를 EXPERIENCE_SURVEY_ENABLED 없이 다시 띄워 제출 → 완료 화면에 설문이 없다.
  세션은 4·5와 별도로 DB에서 평가 행 수·해시만 저장된 것·응답 삭제 뒤 response_id가 null이 되는 것을 확인해 보고한다(값 원문은 출력하지 않는다).
- 화면 수정 의견은 위 "무엇을 만드나" 범위 안에서만 반영한다. 범위를 넘으면 객관식으로 묻는다. 내가 "통과"라고 해야 push한다.

# 커밋과 PR
- 단계별 커밋 예: "docs: 작성 용이성 평가를 4단계로 변경 (#이슈)", "feat: 사용 경험 평가 저장 표와 API 추가 (#이슈)", "feat: 제출 완료 화면에 사용 경험 평가 추가 (#이슈)", "feat: 완료 화면에 제출 내역 바로가기 추가 (#이슈)", "docs: 사용 경험 평가 SPEC과 처리방침 반영 (#이슈)", "docs: 사용 경험 평가 집계 방법 추가 (#이슈)". 사람 통과 전에는 push하지 않는다.
- PR 제목 "[feat] 테스트 기간 사용 경험 평가 (#이슈)". 본문은 README PR 형식으로: 바뀐 것(서버·화면·문서), 사람 결정 8개(4단계 척도와 위 이유 문장 그대로 포함), 기존 시험을 피한 방법(생성자 그대로, 선택 주입, SET NULL·forms 외래 키 없음), SPEC 줄 수 불변 범위와 CR=LF, 시험 결과(gradle XML 합계, 프론트 두 방식), 배포 뒤 할 일(서버 재배포로 V4 적용, 설정은 꺼진 채 시작, 켜기 전에 제외 목록 확정), 리뷰어 안내("응답 화면·제출 코드는 팀원이 만든 부분이라 특히 봐 주세요"), 마지막 줄 Closes #이슈. @ 언급 없음. gh pr create --reviewer Psoyeon1117. 머지하지 않는다.
- PR을 연 뒤 CI와 Vercel 미리보기 결과를 보고한다. 로컬에서 띄운 bootRun·Vite는 사람이 "꺼 줘"라고 할 때 끈다.

# 중단 조건 (멈추고 객관식으로 묻는다, 추천안을 첫 번째에 "(추천)")
- 절대 규칙을 어겨야만 될 때, 기존 시험·판정 기준 파일을 바꿔야만 통과할 때, SPEC 579행 앞 줄 수를 바꿔야만 할 때, Flyway 번호가 V3가 아닐 때, 로컬 DB·포트·bootRun 문제, 사람 결정과 다른 설계가 필요할 때, 같은 실패로 3회차를 넘길 때.

# 보고 형식 (멈출 때마다, 25줄 안)
- 한 일, 바뀐 파일, 시험 결과 건수, SPEC 줄 수·CR=LF, 사람이 볼 것(주소·누를 것·통과 기준), 다음 단계.
`````

### 이어서 보낸 지시 1 — 문구 승인과 오류 코드 (1회차 멈춤 뒤)

`````text
문구 승인안을 읽었다. 아래대로 진행해 줘.

1. 문구: 승인안 그대로 승인한다. 한 곳만 고친다 — docs/experience_survey.md 목차 5의 "백업 7일 뒤 사라짐"은 처리방침 5절("만든 지 8일이 지나면 지웁니다")과 맞춰 "8일"로 쓴다. 본문을 쓸 때도 처리방침 문장과 숫자가 어긋나지 않게 대조한다.
2. privacy 시행일: 2026-11-25로 한다(사람 결정). 10절 변경 이력 줄의 날짜도 2026-11-25로 같게 쓴다.
3. privacy 3절 항목 칸의 "(어느 제출에 대한 평가인지 함께 저장)"은 남긴다(사실이고, 로그인 제출이면 계정과 이어진다는 것을 알리는 편이 맞다).
4. 오류 코드: 1안을 승인한다. 바꾸는 것은 ApiExceptionHandlerTest의 EXPECTED 표에 세 줄을 더하는 것뿐이다 — invalid_experience → 400, already_rated → 409, survey_closed → 409. 기존 줄·단언문·다른 시험은 건드리지 않는다. 커밋을 따로 나누고(예: "test: 사용 경험 평가 오류 코드 매핑 추가 (#161)"), PR 본문의 "기존 시험 변경" 칸에 이 세 줄과 "사람 승인(11/24)"을 적는다. git diff로 그 파일의 변경이 이 세 줄뿐인지 보고한다.
5. 기존 시험 피하는 방법(SubmissionControllerTest STRICT 비교 → 평가 빈이 없는 문맥에서는 experience_token 칸 없음, AccessGoldenTest → 선택 주입)은 그대로 좋다. 다만 실제 서버(빈이 있는 문맥)에서는 설정이 꺼져 있어도 201에 "experience_token": null이 항상 들어가야 한다(SPEC 195행 승인 문구). 이것을 새 시험 하나로 확인한다.
6. 이제 구현을 시작한다. 순서는 말한 대로 V4·서버 → 화면 → 문서. 커밋 전 main을 다시 받아 확인할 것: 그사이 #160이 머지돼 SPEC이 681행이 됐다(243행에 한 줄). 승인안의 줄 번호(aad8371 기준)는 내용으로 다시 찾고, "1~578행 줄 수 불변"은 "### 캡디 추가 개발 앞 줄 수 불변"으로 읽는다. #160은 ResultService·ResponseRepository·ExplorePage·ResultsPage도 고쳤으니 같은 파일을 만지면 main 쪽을 기준으로 맞춘다.
7. 다음 멈춤은 프롬프트의 "사람 확인 2 — 화면"이다.
`````

### 이어서 보낸 지시 2 — 스키마 시험 기대값 (2회차 멈춤 뒤)

`````text
1번으로 한다(사람 승인 11/24). SchemaStartupTest.java의 Flyway가_아키텍처_10절의_테이블을_모두_만든다 시험에서 보여 준 두 곳만 고친다: containsExactlyInAnyOrder 목록 끝에 "experience_ratings" 하나를 더하고, 마지막 버전 기대값 "3"을 "4"로. 검사 방식(정확히 이 목록인지, 마지막 버전이 무엇인지)과 이 파일의 다른 시험, 다른 시험 파일은 건드리지 않는다. V2(#40)·V3(#58) 때와 같은 절차다.
- 커밋을 따로 나눈다: "test: 사용 경험 평가 표를 스키마 시험에 추가 (#161)". git diff로 그 파일 변경이 이 두 곳뿐인지 보고한다.
- PR 본문 "기존 시험 변경" 칸에 ApiExceptionHandlerTest 세 줄과 함께 이 두 곳, "사람 승인(11/24), 마이그레이션 추가 때마다 고치는 시험(V2·V3 선례)"을 적는다.
- .\gradlew.bat cleanTest build를 다시 돌려 결과 XML의 tests·failures·errors·skipped 합계를 보고한다. 프론트도 프롬프트의 시험 명령(두 방식)을 돌린다.
- 통과하면 프롬프트의 "사람 확인 2 — 화면"으로 간다.
`````

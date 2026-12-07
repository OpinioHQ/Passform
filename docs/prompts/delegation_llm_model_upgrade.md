# 위임 기록: 파서·조건 매처 모델 상향 (#155, PR #173)

사후 정리다. 머지 뒤인 2026-12-07에 PR 본문·리뷰·커밋·이슈 본문과 발행한 위임 프롬프트를 읽고 정리했다. 작업 기간은 2026-11-26~11-26이다(한국 시간). 같은 작업 세션은 2026-11-25 밤 측정 위임으로 시작했다.

작성: 위임 프롬프트와 이어서 보낸 지시는 프롬프트 세션이 초안을 쓰고 사람이 검토해 발행했다. 이 기록은 작업 세션이 위 자료와 프롬프트 세션의 대조 메모(공개하지 않는 로컬 기록)를 읽고 정리했고, 사람이 검토한다. 2026-12-07.

## 위임 범위

처음 위임은 측정이었다: 질의 보정 PR #156이 머지된 main에서 빌드(골든·시험 건수·커버리지)를 확인하고 evals를 live로 3회 돌려 결과 파일만 PR로 올린다(코드 변경 없음, 결과는 PR #171). 같은 세션에 이어서 파서 모델 실험, 매처까지 올린 실험을 한 뒤, 정식 PR #173으로 옮겼다.

- PR #173이 바꾼 것: `OpenAiQueryParser`·`LlmConditionMatcher`의 모델 `gpt-6-luna` → `gpt-6.1-terra`, AGENTS.md 7절 모델 표기, 기존 시험 `OpenAiQueryParserTest`의 모델 기대값 한 줄, evals 결과 파일 3개와 `history.csv`
- 바꾸지 않은 것: 프롬프트 파일, 판정 규칙, 평가셋, 러너, reasoning effort·temperature 설정, 주제 분류·요약·임베딩 모델, judge 모델
- 관련 AC: AC21(조건 매칭 정확도), AC35(질의 결과 일치율). AGENTS 7절 "모델 ID를 바꾸면 SPEC과 evals 측정 기록에 함께 적는다" — SPEC에는 모델 ID가 없어 바꿀 곳이 없고, evals 측정 기록은 live 3회의 change와 결과 파일로 남겼다(PR 본문)
- 이슈는 새로 만들지 않고 #155 번호를 썼다(Closes 없음)

## 사람 결정

| 질문 | 답 |
|---|---|
| 측정 세션의 이슈 | 새로 만들지 않고 #155 번호, Closes 없음 |
| 판넬 전에 무엇을 해 보나 | 파서 모델만 올려 시험한다. 머지하지 않는 실험이고 로컬 브랜치를 push하지 않는다 |
| 그다음 | 매처까지 올려 실험한다(사람 선택). 이 지시의 원문은 남아 있지 않다 |
| 정식 PR | 파서·매처 모델 두 줄과 AGENTS 7절 한 줄. 프롬프트·판정 규칙·평가셋은 그대로 |
| 측정 기록 충돌 | PR #171이 먼저 머지되면 `history.csv`는 두 쪽 행을 모두 남기고 run_id 시간순으로만 정렬한다(값은 바꾸지 않는다) |
| PR 올리기 | live 3회 결과를 보고 사람이 "올려"라고 했다(프롬프트 세션 메모) |

승인한 기존 시험 변경(작업 세션에서 사람 승인):

| 시험 | 바꾼 값 |
|---|---|
| `OpenAiQueryParserTest` 73행 | 요청 model 기대값 `gpt-6-luna` → `gpt-6.1-terra`. 모델 상수를 고정해 둔 단언문이다. reasoning·temperature 단언은 그대로 |

## 검증 루프

| 회차 | 무엇을 했나 | 결과 | 다음 회차에서 고친 이유 |
|---|---|---|---|
| 1 | 측정 위임: main `97cc180`에서 빌드, evals live 3회(둘 다 luna) | 시험 992건 실패 0, 골든 66/66, 커버리지(service·domain) LINE 97.9%·BRANCH 90.7%. 질의 일치 평균 85.9%, 조건 매칭 75.8%, 오매칭 11.7%. 결과만 PR #171로 | 질의 실패 중 가장 많은 범주가 "파서가 요약 대상을 잘못 읽음"(EVAL_DESIGN 5절 범주 A)이었다 |
| 2 | 이어서 보낸 지시 1: 파서 모델만 terra로 바꾼 로컬 실험 브랜치(push 안 함), live 3회 | 질의 일치 평균 89.9%(e23 새로 통과, 새 실패 없음), 조건 매칭 75.0%, 오매칭 13.3%. 파서 지연은 앱 로그 기준 terra 2,658ms, luna 2,517ms | 매처는 그대로라 조건 매칭이 회차마다 흔들렸다(범주 D·F) |
| 3 | 매처도 terra로 바꾼 로컬 실험(지시 원문 기록 없음), live 3회 | 질의 일치 평균 92.9%, 조건 매칭 85.8%, 오매칭 1.7%. 매처 지연은 호출당 약 1,253 → 1,856ms. 새 실패 없음, e19·e32만 3/3 실패 | 결과가 좋아 정식 PR로 옮김 |
| 4 | 이어서 보낸 지시 2: 새 브랜치에서 모델 두 줄(`e9c8cb7`)과 AGENTS 7절(`c68a468`). 모델 상수를 고정한 기존 시험 단언 한 줄은 사람 승인 뒤 갱신(`e7ae276`). PR head로 빌드와 live 3회(`7a04150`) | 시험 992건 통과, 골든 66/66. 질의 일치 90.9%, 조건 매칭 87.5%, 오매칭 0%. 사람이 "올려" → PR, CI(`build`, `frontend`, Vercel) 성공 | — |
| 5 | 팀원 변경 요청: PR #171이 먼저 머지돼 `history.csv` 끝에 두 브랜치가 각각 행을 더한 충돌 | `579a9ca`로 main을 받아 두 쪽 행을 모두 남김 | — |
| 6 | 팀원 승인, 머지(2026-11-26 11:28Z) | — | — |
| 7 | 머지 뒤 사람이 서버 재배포(2026-11-29) | 사람이 "재배포 통과"를 알렸다. 확인 안내가 처음에 예시 버튼을 쓰라고 했다가 고쳐졌다 — 예시 버튼은 `{context}`라 파서를 부르지 않는다. 직접 입력한 질문으로 terra 사용을 확인했다(프롬프트 세션 메모) | — |

외부 검토(Codex) 기록은 없다.

## 지시와 다르게 한 것

| 내용 | 이유나 결과 |
|---|---|
| 기존 시험 `OpenAiQueryParserTest` 한 줄을 고침 | 이어서 보낸 지시 2는 시험을 바꾸지 않는다고 했다. 모델 상수를 고정해 둔 단언이라 작업 세션에서 사람 승인을 받고 바꿨다(PR 본문) |

## 결함 주입

기록 없음. 위임 프롬프트와 이어서 보낸 지시에 결함 주입 단계가 없었고, PR 본문에도 없다.

## 시험

- PR head 빌드: 시험 992개 통과, GoldenTest 66/66, 커버리지 LINE 97.9%·BRANCH 90.7%(PR 본문)
- 1회차(main `97cc180`): 백엔드 992건 실패 0, 골든 66/66, 커버리지 LINE 97.9%(3591/3669)·BRANCH 90.7%(1665/1836), 프론트 581/581(작업 세션 보고, 프롬프트 세션 메모)

## 측정

모두 live 3회, 평가셋 33케이스·조건 매칭 40요청이다.

세 단계 비교(3회 평균, PR 본문):

| 단계 | 질의 결과 일치 | 조건 매칭 일치 | 오매칭률 | 출처 |
|---|---|---|---|---|
| 둘 다 luna | 85.9% | 75.8% | 11.7% | PR #171(`history.csv` 13~15행) |
| 파서만 terra | 89.9% | 75.0% | 13.3% | 실험(머지하지 않은 로컬 브랜치, 저장소에 없음) |
| 파서·매처 terra | 92.9% | 85.8% | 1.7% | 실험(머지하지 않은 로컬 브랜치, 저장소에 없음) |

PR head로 잰 live 3회: 결과 파일 `evals/results/2026-11-26T0508.json`·`2026-11-26T0513.json`·`2026-11-26T0518.json`, `evals/results/history.csv` 16~18행(지금 main 기준, 머리 줄 포함 행 번호). change는 `파서매처_terra_반영_1회차`~`3회차`, golden은 `GoldenTest_66/66_통과`, 회차당 호출 148회.

| 지표 | 1회 | 2회 | 3회 | 평균 |
|---|---|---|---|---|
| query_accuracy | 0.9091 | 0.9091 | 0.9091 | 90.9% |
| condition_matching_accuracy | 0.875 | 0.875 | 0.875 | 87.5% |
| mismatch_rate | 0.0 | 0.0 | 0.0 | 0% |
| ungrounded_numbers / privacy_leaks | 0 / 0 | 0 / 0 | 0 / 0 | 0 / 0 |
| evidence_citation_rate | 1.0 | 1.0 | 1.0 | 100% |
| opinion_recall | 0.8 | 0.8 | 0.8 | 80% |
| summary_faithfulness (judge) | 0.96 | 0.96 | 0.92 | 94.7% |
| response_format_rate | 1.0 | 1.0 | 1.0 | 100% |

- 질의 실패는 세 회차 모두 e10·e19·e32다. 실험에서 1/3만 실패하던 e10이 이번엔 3/3 실패라 평균이 실험보다 한 케이스 낮다(PR 본문).
- 조건 매칭에서 틀린 요청은 세 회차 모두 R02·R14·R20·R27·R34이고 모두 놓침이다. luna의 잘못 짝짓기는 없어졌고 더 보수적으로 고른다(PR 본문).
- 1회차부터 `dataset_sha256`이 `2637a42fd2b5`다(11/17 측정은 `73df3a795a6b`). 이 PC의 git 설정으로 평가셋을 LF로 받아서이고 내용은 같다(프롬프트 세션 메모).
- 2·3회차 commit은 `e7ae276-dirty`로 찍혔다. 러너는 tracked 파일이 바뀌면 dirty로 표시하고, 회차마다 `history.csv`가 바뀐다(측정 위임 프롬프트에 적은 러너 동작).
- 대가: 응답 지연이 늘었다. 실험 로그 기준 매처는 호출당 약 +0.6초, 파서는 약 +0.9초다. 두 용도의 호출 단가가 올라간다(PR 본문).

## 알려진 한계·미룸

- 남은 질의 실패: e19는 평가셋 기대값 문제(백로그 5, 기대값은 사람이 확정), e32는 #155 범위 밖에서 따로 결정, e10은 이번 측정에서 3/3 실패(백로그 4, 매처 원인 분석)(PR 본문)
- 강의 90 기준점은 이 모델로 따로 잰다(PR 본문)
- 실험 두 단계의 결과 파일은 로컬 브랜치에만 있고 저장소에는 없다

## 수용 판단

- **판정:** 수용.
- **근거:** 같은 PC·같은 평가셋으로 세 단계를 각각 live 3회 재서 비교했고, PR head로 다시 잰 3회에서 질의 결과 일치 90.9%, 오매칭 0%, 0건 지표(근거 없는 숫자·개인정보) 그대로였다. 사람이 이 결과를 보고 PR을 올리게 했고, 기존 시험 한 줄 변경은 사람이 승인했다. 팀원 변경 요청(측정 기록 충돌)을 해결한 뒤 팀원이 승인하고 머지했다.
- **사람 확인:** 머지 뒤 재배포에서 직접 입력한 질문으로 새 모델 사용을 확인했다(프롬프트 세션 메모). 그 밖의 사람 확인 결과는 기록 없음.

## 원본 프롬프트

공개하지 않는 로컬 파일을 가리키는 줄이 없어 뺀 줄은 없다. 실제로 붙여 넣은 그대로다. 첫 프롬프트는 측정 위임(결과는 PR #171)이고, 같은 세션에 이어서 보낸 지시로 PR #173이 됐다.

`````text
이번 작업은 Passform의 측정만 한다: 지금 main에서 (1) 빌드로 골든 통과·백엔드 시험 건수·커버리지를 확인하고 (2) AI 결과 탐색 평가(evals)를 live로 3회 돌린 뒤 (3) 결과 파일만 작은 PR로 올린다. 코드는 한 줄도 고치지 않는다. 나는 ye-nni, 리뷰어는 Psoyeon1117, 셸은 Windows PowerShell 5.1(Bash 도구도 있음). 서브에이전트는 쓰지 않는다.

배경: 질의 보정 PR #156이 머지됐지만 머지된 코드로는 evals를 다시 재지 않았다. evals/EVAL_DESIGN.md 4절 "주기"(판정 규칙을 바꾸면 골든을 통과한 main 커밋에서 evals)와 PR #156 본문("머지 뒤 main에서 새 베이스라인을 다시 돌려야 함")대로 재측정한다. 공모전 판넬(11/27)에 이 숫자를 쓴다. 강의 90의 "기준점"(평가셋에 케이스를 더한 뒤 재는 것)은 아니다.

# 읽을 것 (시작 전에)
- AGENTS.md(자동). 특히 4절(판정 기준 파일 — evals/evalset.jsonl, EVAL_DESIGN.md, judge_prompt.md, fixtures/ 는 건드리지 않음), 5절, 7절(키는 OS 환경변수 OPENAI_API_KEY로만, 출력 금지).
- evals/README.md 전체, evals/EVAL_DESIGN.md 1절(지표)·4절(러너·기록·주기)·5절(베이스라인 표), evals/results/history.csv(열 이름과 11/17·11/22 줄 — change·golden 형식 선례).
- build.gradle의 test·jacoco 부분(커버리지는 service·domain만, 70% 기준).

# 시작 확인
1. C:\Opinio 본 폴더와 그 브랜치는 건드리지 않는다. C:\Opinio에서 git fetch origin 뒤 git worktree add C:\Opinio\_local\wt-panel-measure -b chore/evals-remeasure-156 origin/main. 이후 그 폴더에서만 일한다. 폴더·브랜치가 이미 있으면 멈추고 묻는다.
2. git rev-parse --short HEAD가 origin/main(97cc180 예상)과 같은지 보고한다. 다르면(main이 더 나아갔으면) 그 커밋으로 진행하고 해시를 보고한다.
3. C:\Opinio\.env를 worktree 루트로 복사(빌드 시험의 DB용). worktree를 지울 때까지 두고 커밋하지 않는다. 값은 출력하지 않는다.
4. OPENAI_API_KEY가 OS 환경변수에 있는지만 확인한다(있음/없음만, 값 출력 금지). 없으면 멈추고 묻는다.

# 절대 규칙
- git stash를 쓰지 않는다(push·pop·apply·drop 모두 — 모든 worktree가 같은 stash를 쓴다). git -C C:\Opinio 로 하는 쓰기 명령도 쓰지 않는다.
- 코드·시험·평가셋·judge·fixture·러너·SPEC·문서를 고치지 않는다. 바뀌는 파일은 러너가 만드는 evals/results/ 아래 결과뿐이다.
- live는 회차마다 --max-calls 200. 상한에 닿아 멈추면(hold:incomplete) 상한을 올리거나 다시 돌리지 말고 멈춰 보고한다. 3회를 넘게 돌리지 않는다.
- 커밋은 README 형식(50자 이내, 파일명 금지), 에이전트 이름·생성 문구·Co-Authored-By 없음. git add는 경로를 명시하고 git diff --cached --name-only로 확인한 뒤 커밋한다. .env, evals/stored/, build/ 는 커밋하지 않는다.

# 1단계 — 빌드 (골든 통과 확인 + 시험 건수 + 커버리지)
- docker ps로 5432를 쓰는 DB 컨테이너가 있는지 본다. 있으면 그 DB를 같이 쓰고 그 컨테이너는 건드리지 않는다(다른 세션과 gradle 시험을 동시에 돌리지 않는다). 없으면 worktree에서 docker compose up -d db.
- .\gradlew.bat cleanTest build 를 돌린다. 실패하면 멈추고 보고한다(evals로 넘어가지 않는다 — 골든을 통과한 커밋에서만 잰다).
- 보고할 숫자:
  - build/test-results/test/*.xml 합계: tests·failures·errors·skipped, 그중 *GoldenTest 클래스의 tests 합계(= golden 값).
  - build/reports/jacoco/test/jacocoTestReport.xml 최상위 counter의 LINE·BRANCH 커버리지(covered/(covered+missed), 소수 첫째 자리 %, 분자·분모). 대상은 service·domain 계층뿐이라는 것도 적는다.
- 프론트: frontend\.env.example을 frontend\.env로 복사, npm ci, 그다음 npm test -- --maxWorkers=2 --minWorkers=1 의 시험 파일 수·시험 수·통과 수. (그냥 npm test는 이 PC에서 시간 초과로 실패할 때가 있어 이번엔 돌리지 않는다.)

# 2단계 — evals live 3회
- 골든 값은 1단계 결과로 GoldenTest_<통과>/<전체>_통과 형식(공백 없이, 선례 그대로).
- 회차마다 아래처럼 돌린다(change는 공백 없이, 회차 번호만 바꾼다). PowerShell에서 한글·#이 깨지면 Bash 도구로 ./gradlew evals --args="..." 로 돌린다.
  .\gradlew.bat evals --args="--mode live --max-calls 200 --change #156_머지뒤_재측정_1회차 --golden GoldenTest_<통과>/<전체>_통과"
- 1회차가 끝나면 history.csv 마지막 줄의 change·golden이 한글 그대로 들어갔는지 본다. 깨졌으면 멈추고 보고한다(파일을 손으로 고치지 않는다).
- 회차 사이에 git status --porcelain을 보고, 바뀐 tracked 파일이 evals/results/history.csv뿐인지 확인한다(2·3회차 commit이 97cc180-dirty로 찍히는 이유 — 11/22 #156 측정과 같다).
- judge 라벨 작업은 하지 않는다. 결과 JSON을 읽어 숫자를 보고하는 것은 괜찮다.

# 3단계 — 보고하고 멈춘다 (25줄 안)
- 1단계: 백엔드 tests·failures·errors·skipped, 골든 통과/전체, 커버리지 LINE·BRANCH %(분자/분모), 프론트 시험 파일 수·시험 수·통과 수.
- 2단계 표: 지표마다 1·2·3회차 값과 3회 평균, 그 옆에 11/17 베이스라인 평균(EVAL_DESIGN 5절)과 11/22 #156 개발 코드 평균(history.csv 2026-11-22 세 줄)을 나란히. 지표는 history.csv 열 순서(query_accuracy, condition_matching_accuracy, mismatch_rate, ungrounded_numbers, privacy_leaks, injection_failures, evidence_scope_violations, evidence_citation_rate, theme_classification_accuracy, opinion_recall, summary_faithfulness, response_format_rate)와 met_status, calls_live.
- 질의 결과에서 실패한 케이스 id(회차별)와, 11/17 베이스라인 대비 새로 통과·새로 실패한 케이스 id. 특히 e11·e22·e23·e28·e30·e31·e32(EVAL_DESIGN 5절 범주 A·B·C)의 회차별 통과 여부.
- 바뀐 파일 목록(git status --porcelain --untracked-files=all). evals/results/ 아래 3개 결과 JSON + history.csv 말고 다른 것이 생겼으면 무엇인지(예: 라벨 시트) — 커밋하지 않는다.
- 여기서 멈춘다. 내가 "올려"라고 해야 4단계를 한다.

# 4단계 — PR (사람이 "올려"라고 한 뒤)
- git add evals/results/<세 run_id>.json evals/results/history.csv 만. 커밋 예: "chore: 질의 보정 머지 뒤 evals 재측정 결과 (#155)".
- git fetch 뒤 git merge-tree --write-tree --name-only origin/main HEAD 로 충돌 확인(그사이 main에 history.csv를 바꾼 머지가 있으면 멈추고 묻는다).
- PR 제목 "[chore] 질의 보정 머지 뒤 evals 재측정 결과 (#155)". 본문(README PR 형식): 왜(EVAL_DESIGN 4절 주기, PR #156 본문), 무엇(main 커밋 해시, live 3회, --max-calls 200, 코드 변경 없음, 2·3회차 -dirty는 history.csv 때문), 결과 표(3단계 표 그대로), 강의 90 기준점이 아님(평가셋에 A3·A4를 더한 뒤 따로 잰다), 관련 이슈 #155(Closes 없음 — #155 남은 항목은 그대로). @ 언급 없음. gh pr create --reviewer Psoyeon1117. 머지하지 않는다.
- PR을 연 뒤 CI 결과를 보고한다.

# 중단 조건 (멈추고 객관식으로 묻는다, 추천안 첫 번째 "(추천)")
- 빌드·골든 실패, OPENAI_API_KEY 없음, live가 상한에 닿거나 오류로 끝남, history.csv 한글이 깨짐, 결과 말고 다른 tracked 파일이 바뀜, DB·포트 문제, 같은 실패로 3회차를 넘길 때.
`````

### 이어서 보낸 지시 1 — 파서 모델 상향 실험 (1회차 뒤)

`````text
PR은 그대로 두고(브랜치 chore/evals-remeasure-156에 커밋·push 추가 금지), 같은 worktree에서 실험을 하나 더 해 줘. 파서 모델만 올렸을 때 AI 탐색 질의 결과 일치율이 오르는지 본다. 머지하지 않는 실험이고, 결과는 공모전 판넬에 "실험"으로만 쓴다. 실제 반영은 12/2 기준점 뒤 개선 회차에서 따로 한다.

# 준비
- git status로 PR 브랜치에 커밋 안 된 tracked 변경이 없는지 본다(라벨 시트 같은 untracked는 그대로 둔다). 있으면 멈추고 보고.
- git switch -c exp/parser-model-terra origin/main (stash 금지 — 필요하면 멈추고 묻는다).
- src/main/java/com/opinio/passform/llm/OpenAiQueryParser.java 37행 MODEL 상수만 "gpt-6-luna" → "gpt-6.1-terra"로 바꾼다. 매처·분류·요약·프롬프트·평가셋·러너는 바꾸지 않는다. 같은 클래스에 temperature·reasoning 설정이 있으면 그대로 둔다.
- 로컬 커밋만 한다(push 금지): "chore: 파서 모델 상향 실험 (#155)". 커밋 해시를 보고한다. 이 브랜치는 push하지 않는다.

# 실행 — live 3회 (앞의 3회와 같은 방식)
- .\gradlew.bat evals --args="--mode live --max-calls 200 --change 실험_파서모델_terra_1회차 --golden 실험_골든미실행" (2·3회차는 번호만 바꿈). 한글이 깨지면 Bash 도구로.
- 1회차에서 파서 호출이 모델·설정 문제로 실패하면(llm_unavailable, 400 등 — 결과 JSON의 오류나 앱 로그로 확인) 2회차로 가지 말고 멈춰 오류 내용(키 값 제외)을 보고한다. 설정을 고쳐 다시 돌리지 않는다.
- 상한 200에 닿으면 멈춘다. 3회를 넘게 돌리지 않는다.

# 보고 (20줄 안, 끝나면 멈춘다)
- 실험 커밋 해시, 세 run_id, calls_live.
- 표: query_accuracy, condition_matching_accuracy, mismatch_rate, ungrounded_numbers, privacy_leaks, injection_failures, evidence_citation_rate, opinion_recall, summary_faithfulness, response_format_rate — 회차별·평균, 옆에 바로 앞 측정(같은 PC, gpt-6-luna) 평균.
- 질의 실패 케이스 id 회차별, 앞 측정 대비 새로 통과·새로 실패. 특히 e23·e32·e22·e10·e12·e19.
- (결과 JSON에 있으면) 파서 호출의 평균 지연·토큰을 앞 측정과 비교.
- 바뀐 파일(git status --porcelain --untracked-files=all). 아무것도 커밋·push하지 않았음을 확인.
- 끝나면 git switch chore/evals-remeasure-156 으로 돌아가지 말고 그대로 멈춘다(돌아갈지는 내가 정한다).
`````

### 이어서 보낸 지시 — 매처까지 올린 실험 (2회차 뒤)

원문 기록 없음. 프롬프트 세션이 이 지시를 파일로 남기지 않았다. 실험 결과는 3회차 줄에 있다.

### 이어서 보낸 지시 2 — 정식 PR로 (3회차 뒤)

`````text
결과 좋다. 이제 파서·매처 모델 상향을 정식 PR로 올린다. 실험 브랜치(exp/parser-model-terra)는 push하지 말고 그대로 둔다. stash 금지, git -C C:\Opinio 쓰기 금지, 서브에이전트 금지.

# 1. 브랜치
- git fetch origin → git switch -c fix/llm-model-upgrade origin/main (같은 worktree, untracked 라벨 시트는 그대로 둔다).

# 2. 바꿀 것 (이것만)
- src/main/java/com/opinio/passform/llm/OpenAiQueryParser.java MODEL "gpt-6-luna" → "gpt-6.1-terra"
- src/main/java/com/opinio/passform/llm/LlmConditionMatcher.java MODEL "gpt-6-luna" → "gpt-6.1-terra"
- AGENTS.md 7절 개발 환경의 AI 줄(116행): 파서·조건 매처는 gpt-6.1-terra(reasoning effort none, temperature 0), 주제 분류는 gpt-6-luna(reasoning effort none, temperature 0), 요약문 생성은 gpt-6.1-terra(reasoning effort none), 임베딩 text-embedding-3-small — 지금 문장 모양을 유지하고 모델만 맞춘다. AGENTS 7절 "모델 ID를 바꾸면 SPEC과 evals 측정 기록에 함께 적는다": SPEC에는 모델 ID가 없어 바꿀 곳이 없다(git grep으로 다시 확인해 보고), evals 측정 기록은 아래 live 3회의 change와 결과 파일로 남긴다.
- 바꾸지 않는 것: 주제 분류(ThemeClassifier)·요약(SummaryWriter)·임베딩·judge(EVAL_DESIGN.md 93행, 보호 파일)·프롬프트 파일·평가셋·러너·시험·SPEC·처리방침. docs/spikes·docs/prompts의 옛 모델 이름은 과거 기록이라 그대로.
- 커밋(경로 명시 add, git diff --cached --name-only 확인, 에이전트 이름·서명 없음): "fix: 파서와 조건 매처 모델 상향 (#155)", "docs: 운영 정보의 모델 표기 갱신 (#155)".

# 3. 확인과 측정
- .\gradlew.bat cleanTest build (DB는 이 worktree의 기존 DB 컨테이너를 다시 켜서 쓴다 — 다른 컨테이너는 건드리지 않음). 시험·골든 합계와 커버리지를 보고. 실패하면 멈춘다.
- live 3회(커밋한 PR 브랜치 그대로, 이 PR의 근거): .\gradlew.bat evals --args="--mode live --max-calls 200 --change 파서매처_terra_반영_1회차 --golden GoldenTest_<통과>/<전체>_통과" (2·3회차 번호만). 상한에 닿거나 호출 오류면 멈춘다. 3회 넘게 돌리지 않는다.
- 결과 커밋: evals/results/<세 run_id>.json + evals/results/history.csv 만. "chore: 모델 상향 뒤 evals 측정 결과 (#155)". 라벨 시트는 넣지 않는다.

# 4. 보고하고 멈춘다 (20줄 안)
- 바뀐 파일과 diff 요약(AGENTS 116행 고치기 전·후 문장 그대로), SPEC에 모델 ID가 없다는 grep 결과.
- 빌드 합계, live 3회 표(query_accuracy, condition_matching_accuracy, mismatch_rate, ungrounded_numbers, privacy_leaks, evidence_citation_rate, opinion_recall, summary_faithfulness, response_format_rate — 회차별·평균, 옆에 실험 평균 92.9/85.8/1.7과 luna 평균 85.9/75.8/11.7), 실패 케이스 id.
- 내가 "올려"라고 해야 push·PR.

# 5. PR ("올려" 뒤)
- git fetch → git merge-tree --write-tree --name-only origin/main HEAD. PR #171이 먼저 머지돼 history.csv가 충돌하면 git merge origin/main 으로 받고, 충돌은 두 쪽 행을 모두 남기고 run_id 시간순으로 정렬하는 것만 한다(값은 한 글자도 바꾸지 않는다). 그 밖의 충돌이면 멈춘다.
- PR 제목 "[fix] 파서와 조건 매처 모델 상향 (#155)". 본문(README PR 형식): 왜(평가 실패 분석 — 범주 A 파서 오독·D 매처 흔들림, EVAL_DESIGN 5절), 바꾼 것(모델 두 줄 + AGENTS 116행, 프롬프트·판정 규칙·평가셋은 그대로), 근거 표 세 단계(둘 다 luna 85.9/75.8/11.7 — PR #171, 파서만 terra 89.9/75.0/13.3, 파서·매처 terra 실험 92.9/85.8/1.7 — 실험은 머지 안 한 로컬 브랜치), 이 PR head로 잰 live 3회 표, 대가(파서·매처 응답 지연 증가 — 실험에서 매처 호출당 약 +0.6초, 파서 약 +0.9초, 단가 상승), 남은 실패(e19 평가셋 기대값 — 백로그 5, e32 — #155 범위 밖 결정), 머지 뒤 서버 재배포 필요, 강의 90 기준점(A7)은 이 모델로 따로 잰다, 관련 이슈 #155(Closes 없음). @ 언급 없음. gh pr create --reviewer Psoyeon1117. 머지하지 않는다.
- PR을 연 뒤 CI 결과를 보고한다.
`````

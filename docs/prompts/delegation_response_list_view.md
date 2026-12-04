# 위임 기록: 결과 응답별 보기 (#159, PR #160)

머지 뒤인 2026-12-04에 PR과 작업 대화 기록을 보고 정리했다. 작업일은 2026-11-24다.

## 구현

- `GET /forms/{form_id}/responses`: 모든 버전의 남은 제출 응답 ID를 제출 시각 순서로 준다. 시각이 같으면 응답 ID 순서다.
- 결과 화면에 「응답별 보기」 탭을 더했다. 탭을 처음 열 때만 목록을 부르고, 이 탭에서는 AI 탐색 결과 자리를 숨긴다.
- 응답 상세 API가 폼의 응답 전체를 읽고 1건을 고르던 것을 1건만 읽도록 고쳤다.

## 사람이 정한 답

| 질문 | 답 |
|---|---|
| 이슈 초안과 SPEC 문구 | 초안대로 승인 |
| 1순위 골든을 둘지 | 두지 않고 단위 시험으로 대체한다 |
| 응답 상세가 폼의 응답 전체를 읽는 문제를 후속 이슈로 넘길지 | 이 PR에서 고친다. 새 조회 메서드 `findSubmittedNotDeleted`를 승인 |

마지막 질문에서 AI는 처음에 비용이 "20배"라고 설명했다. 정확하지 않아 "한 화면이 상세를 20번 부르고, 부를 때마다 폼의 응답 전체를 읽는다"로 바로잡았다.

## 회차

| 회차 | 한 일 | 결과 |
|---|---|---|
| 1 | 목록 API와 탭 구현, 새 시험(백엔드 `ResponseListApiTest`, 화면 `ResultsDashboard.responses.test.tsx`) | 화면 시험이 로컬 설정(`.env.local`의 `VITE_USE_API=true`) 때문에 실패. `VITE_USE_API=false`로 실행 |
| 2 | 화면 시험 전체 재실행 | 관계없는 파일 4~5건이 5초 시간 초과. 변경 전 코드에서도 나고 main CI는 통과해 PC 부하로 판단 |
| 3 | 결함 주입 5종 | 모두 해당 시험이 실패 |
| 4 | 응답 상세를 1건만 읽도록 수정(`293865a`), 결함 주입 3종 | 모두 기존 시험이 실패. `./gradlew build` 925건 통과 |

화면 시험 전체 491건은 4회차 전에 통과했다. 4회차는 화면 코드를 바꾸지 않아 다시 돌리지 않았다.

## 지시와 다르게 한 것

| 내용 | 이유 |
|---|---|
| `versionLabel`을 별도 파일로 나눔 | 파일끼리 서로 불러오는 순환이 생김 |
| 응답 타입을 `types/results.ts`에 둠 | `types/api.ts`는 다른 타입 파일을 다시 내보내기만 하고, `ResponseDetail`도 `results.ts`에 있음 |
| 제출 시각이 같은 시험 데이터는 시계를 고정하고 DB에 직접 넣어 만듦 | Spring의 시계를 바꾸면 시험용 서버 설정이 하나 더 뜸 |

## 결함 주입

| 주입 | 실패 |
|---|---|
| 목록을 다시 정렬하지 않음 | 2 |
| 시각이 같을 때 `UUID.compareTo`로 비교 | 1 |
| 목록 API의 소유권 확인을 뺌 | 1 |
| 결과 화면을 열 때 목록을 부름 | 3 |
| AI 탐색 결과 숨김을 뺌 | 1 |
| 응답 상세 조회에서 폼 조건을 뺌 | `AC62_다른_폼의_응답_ID는_404다` |
| 응답 상세 조회에서 제출 상태 조건을 뺌 | `제출되지_않았거나_삭제된_응답의_상세는_404다` |
| 응답 상세 조회에서 삭제 조건을 뺌 | `제출되지_않았거나_삭제된_응답의_상세는_404다` |

## 리뷰

1차에서 승인됐다. SPEC 행 번호 밀림과 인수 조건 표의 시험 위치 표기는 머지를 막지 않는 의견으로 남았다.

## 사람 화면 확인

수정이 끝난 뒤 로컬에서 실제 화면을 실행해 기능이 모두 작동하는 것을 확인했다. 확인한 날짜와 항목별 결과는 PR과 작업 대화에 남아 있지 않다.

## 수용 판단

- **판정:** 수용.
- **근거:** 프롬프트대로 수정이 끝난 뒤 로컬에서 실제 화면을 실행해, 원하는 기능이 모두 잘 작동하는 것을 확인했다.

## 원본 프롬프트

`````text
### [구현 내용]

`main`에서 `feat/response-list-view` 브랜치를 만들고, 결과 대시보드에 "응답별 보기" 탭과 그 탭이 쓸 응답 목록 API를 더한다. 셸은 PowerShell 또는 Git Bash. 탐색 도우미 예시 문구는 별도 위임이라 이번 범위가 아니다.

### [목표]

- 제작자가 결과 화면에서 제출 응답을 한 건씩 볼 수 있다.
- 기존 결과 대시보드·탐색 도우미·내보내기 동작은 바뀌지 않는다.

### [절대 규칙]

**AGENTS.md 3~5절을 따른다.**

**응답 목록 API (사람이 정함)**
- `GET /forms/{form_id}/responses`, 제작자만 쓸 수 있다. 권한·404 처리는 같은 컨트롤러(`ResultController`)의 `GET /forms/{form_id}/responses/{response_id}`와 같게 한다.
- 돌려주는 것은 `{response_ids: [...]}`뿐이다. 페이지로 나누지 않는다.
- 대상은 결과 대시보드와 같다. 모든 버전의, 제작자가 삭제하지 않은 `submitted` 응답이다.
- 순서는 제출 시각 오름차순이고, 같으면 응답 ID 오름차순이다.
- 기존 `ResponseRepository.findSubmittedNotDeletedByFormId`의 쿼리와 순서(버전 → 제출 시각 → ID)는 바꾸지 않는다. 내보내기 행 순서가 이 순서를 쓴다. 그 결과를 service에서 위 순서로 다시 정렬해 돌려준다. 새 repository 메서드가 필요하면 멈추고 묻는다.
- 응답 DTO는 `domain/result`에 두고, 프론트 타입은 `frontend/src/types/api.ts`에 같은 이름으로 둔다(AGENTS 5절).

**응답별 보기 탭 (사람이 정함)**
- 탭 줄의 "통합 보기"와 버전 탭 옆에 "응답별 보기" 탭을 둔다. 한 탭에서 모든 버전의 응답을 보여 준다. 탭은 기존 `ViewTab`(role=tab, aria-selected)을 쓴다.
- 목록은 `ListResult`를 그대로 재사용하고, 동작과 화면은 바꾸지 않는다.
  - `ExplorePage.tsx`가 이미 `ResultsPage.tsx`에서 import하므로(30행), `ResultsPage`가 `ListResult`를 가져오면 순환 import가 생긴다.
  - 그래서 `ListResult`를 공통 파일(예: `pages/ListResult.tsx`)로 옮긴다.
  - `ExplorePage.tsx`는 `export { ListResult } from './ListResult'`로 다시 내보낸다. 기존 시험(`ExplorePage.attachments.test.tsx`가 `ExplorePage`에서 `ListResult`를 가져옴)이 그대로 통과해야 한다.
- `ResultsDashboard`에 선택(optional) props를 더한다: 응답 목록을 불러오는 함수, `loadResponse`, `formId`.
  - `routes/creatorRoutes.tsx`의 `renderDashboard`(182행)에서 넘긴다.
  - props가 없으면 탭을 그리지 않는다. 기존 시험처럼 `results`만 넘기는 곳은 지금과 같아야 한다.
- 목록 API는 응답별 보기 탭을 처음 누를 때 한 번만 부른다. 결과 화면을 열 때 부르지 않는다.
- 응답별 보기 탭에서는 AI 탐색 결과 자리(`aiResult`)를 숨긴다. AI 목록의 "응답 1"과 탭의 "응답 1"이 다른 응답이라 헷갈리기 때문이다. 탐색 도우미(`aside`)는 그대로 둔다.
- 응답이 0건이면 기존 안내("아직 제출된 응답이 없어요.")만 보이고 탭 안에 같은 안내를 또 두지 않는다. 목록을 불러오지 못하면 탭 안에 안내를 둔다.
- 화면 문구는 AGENTS.md 5절을 따른다. 응답 ID·q1·v1을 보이지 않고 "응답 1", "폼 버전 1"로 쓴다.
- 가짜 데이터 모드(`VITE_USE_API=false`)의 결과 화면은 지금처럼 대기 문구만 보인다. 기존 시험(`ResultsPage.test.tsx` 181~197행)을 그대로 통과해야 한다.

**SPEC (에이전트 초안 → 사람 승인)**
- 더할 문구는 두 곳이다.
  - SPEC 53행: 대시보드 설명에 "응답별 보기"
  - 5절 API 표(241~243행 근처): 새 목록 API 한 행(대상·순서 포함)
- 근거 AC는 AC19(결과 대시보드)·AC62(응답 상세)로 적는다. 새 AC는 만들지 않는다(사람이 정함).
- 새 정렬 순서는 SPEC의 API 행에만 적는다. AGENTS.md 5절 순서 목록은 고치지 않는다(사람이 정함).
- 문구는 커밋 전에 보고에 원문으로 적고, 사람 승인 뒤에 커밋한다. `docs/SPEC.md`는 CRLF다. 고친 뒤 CR 수와 LF 수가 같아야 한다.

**하지 않는 것**: `ListResult`·`presetGroups`의 동작 변경, 탐색 예시 문구 변경, 분석(`analyze`) API 변경, 기존 응답 조회 쿼리 변경, AGENTS.md 수정, 골든 케이스 추가·수정. 성능 개선(상세 API가 부를 때마다 폼의 응답을 모두 읽는 것)은 범위 밖이고 보고에만 적는다.

**읽기 전용**: AGENTS.md 4절의 잠긴 파일 전체.

**결함 주입 확인**
- 새 시험마다, 구현을 잠시 되돌리면 그 시험이 실패하는지 본다.
- 바꿔 볼 것: 목록 순서 바꾸기, 다른 사용자의 폼 막기 풀기, 탭을 열기 전에 목록 API 부르기.
- 테스트 결과(백엔드 XML, 프론트 실행 출력)로 그 회차가 실제로 돌았는지 확인한다. 실행 기록이 없는 회차는 무효로 하고 다시 돌린다.

**멈추고 물을 때**: 같은 실패로 3회차 초과, 2시간 초과, 잠긴 파일을 바꿔야만 통과, 위와 SPEC에 없는 판단. 질문은 객관식으로 한다.

### [참조]

| 무엇 | 위치 |
|---|---|
| 대시보드 정의 | `docs/SPEC.md` 53행, AC19(509행), 결과 API 표 241~243행 |
| 대시보드 탭 | `frontend/src/pages/ResultsPage.tsx`의 `ResultsDashboard`(211행~, 탭 줄 221행, AI 결과 자리 251행, 0건 안내 252~256행), `ViewTab`(178행) |
| 대시보드를 그리는 곳 | `frontend/src/routes/creatorRoutes.tsx` 171행(가짜 데이터 모드), 182행(`renderDashboard`) |
| 목록 컴포넌트 | `frontend/src/pages/ExplorePage.tsx`의 `ListResult`(106행~) |
| 프론트 API | `frontend/src/api/client.ts` 273~275행(`results`, 응답 상세), `frontend/src/types/api.ts` |
| 백엔드 | `controller/ResultController.java`(29~40행), `service/.../ResultService.java`(응답 상세 67~74행), `repository/ResponseRepository.java`(20~29행), `config/SecurityConfig.java` |
| 시험 | `src/test/.../controller/ResultApiTest.java`, `frontend/src/pages/ResultsPage.test.tsx`, `ResultsDashboard.text.test.tsx`, `ExplorePage.attachments.test.tsx` |
| 화면 규칙 | AGENTS.md 5절(프론트엔드), 6절(완료의 정의) |

### [완료 기준]

1. 백엔드 시험이 통과한다.
   - 순서: 제출 시각 오름차순. 여러 버전이 섞여도 제출 시각 순서인지, 제출 시각이 같으면 응답 ID 순서인지(고정 `Clock` 사용)
   - 대상: `in_progress`·`abandoned`·삭제된 응답이 빠지는지, 목록의 ID 수가 `/results`의 `response_count`와 같은지, 응답 0건이면 `{response_ids: []}`
   - 권한: 남의 폼은 403, 없는 폼·UUID가 아닌 `form_id`는 404, 비로그인은 401(새 시험으로 쓰고 기존 시험은 고치지 않음)
2. 프론트 시험이 통과한다.
   - 탭이 보이고, 누르면 aria-selected가 바뀌고 목록이 "응답 1"부터 나오는지
   - 탭을 열기 전에는 목록 API를 부르지 않는지
   - 통합 보기로 돌아오면 문항 카드가 다시 보이는지
   - 21건 이상이면 "더 보기"가 나오는지, 상세 링크가 새 탭으로 열리는지
   - 응답별 보기에서 AI 결과 자리가 숨는지, 응답 ID·v1이 화면에 보이지 않는지
   - 불러오기 실패 안내
   - 기존 시험(`ResultsPage.test.tsx`의 가짜 데이터 모드, `ResultsDashboard.text.test.tsx`, `ExplorePage.attachments.test.tsx`)이 그대로 통과하는지
3. `./gradlew build`, `frontend`의 `npm run lint`·`npm run typecheck`·`npm test`가 통과한다.
4. 결함 주입으로 새 시험이 실패하는 것을 확인했다.
5. 사람이 실제 화면에서 확인할 절차를 보고에 적는다. 한 번에 따라 할 수 있게 어디를 누르고 무엇이 보여야 하는지까지 적는다.
   - 폼 버전이 2개 이상인 폼으로 응답별 보기 탭을 열고, 버전 배지와 제출 순서를 본다.
   - 응답 1의 상세 보기를 연다.
   - 탐색 도우미로 목록 결과를 띄운 채 응답별 보기 탭을 열어 AI 결과가 숨는지 본다.
   - 응답이 0건인 폼에서 안내가 한 번만 보이는지 본다.

### [깃허브 규칙]

- 커밋·이슈·PR·브랜치 형식은 README.md의 Github 절을 따른다.
- 이슈는 새로 만든다. 이슈 본문을 먼저 보고에 적고, 사람 승인 뒤에 만든다. 이슈에 "1순위 골든: 없음(사람 결정, 단위 시험으로 대체)"을 적는다.
- 사람 승인 뒤에만 커밋·push·PR을 한다. PR 제목은 `[feat] 결과 응답별 보기 (#이슈번호)`, 본문은 README.md를 따른다.
- 커밋·PR에 Co-Authored-By나 생성 문구를 넣지 않는다(AGENTS 5절).
- 리뷰어는 `gh pr create --reviewer ye-nni`로 지정한다.

### [보고]

- 보고 순서: 실행한 명령과 결과 / 완료 기준 항목별 결과 / 테이블 표 / 추가한 의존성과 이유 / 지시와 다르게 한 것 / 판단이 필요해 멈춘 것 / PR 링크와 CI 결과.
- 테이블 표: 새 시험마다 무엇을 확인하는지 한 줄씩, 결함 주입 항목별 기대 결과와 실제 결과.
- 이슈 본문, 더할 SPEC 문구의 원문, 사람 화면 확인 절차.
- 알려 둘 것: 대시보드의 단답·장문 답 목록은 최근 제출부터 보이는데 응답별 보기는 오래된 제출부터 보인다(사람이 정한 순서).
`````

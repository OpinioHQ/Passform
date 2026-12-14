# Passform

<p align="center">
  <img src="docs/images/main_banner.jpg" alt="Passform 소개 이미지. 작성부터 제출 이후까지 모든 폼 관리를 한 곳에서 완벽하게" width="100%">
</p>

**받은 폼을 한곳에 모아 두고, 마감 전에 챙기고, 제출한 답을 다시 볼 수 있는 응답자 중심의 통합 폼 서비스**

2026년 2학기 AI캡스톤디자인 · Opinio(오피니오) 팀


**바로 가기** · [간단하게 Passform 체험해보기](https://app.passform.kr/f/2lpdxQTFYXDPU3ioPYO22A) · [서비스](https://app.passform.kr) · [사용자 가이드](#사용자-가이드) · [협업 방식](#-협업-방식)

---

## 💡 프로젝트 개요

> **Passform은 신청·설문 폼에 자주 응답하는 대학생을 대상으로, 여기저기 흩어진 폼을 챙기고 관리하는 번거로움을 해결하는 통합 폼 서비스입니다.**

Passform은 팀원의 경험에서 시작했습니다. 동아리 신청서와 설문조사에 여러 차례 응답하면서 폼을 통합해 관리할 시스템이 없다는 점에 불편을 느꼈고, 이를 직접 해결하고자 Passform을 기획했습니다.


### 문제 정의


> **받은 폼을 한곳에서 관리할 방법이 없어, 응답자는 폼을 찾고 챙기고 다시 확인하는 데 불필요한 시간과 노력을 씁니다.**


<details>
<summary><b> 문제1. 받은 폼을 찾느라 헤맵니다</b></summary>
<br>
	
`작성 전` 수 많은 폼들이 단체 대화방, 메일, 게시글 등 여러 곳으로 흩어져 도착합니다. 
링크를 받은 순간에는 나중에 쓰려고 두지만, 새 연락이 계속 쌓이면 그 링크는 위로 밀려 어디에 있는지 찾기 어려워집니다. 

마감이 다가와서야 대화방을 뒤지며 링크를 찾거나, 놓치지 않으려고 메모장이나 북마크에 따로 기록해 두어야 합니다. 
폼을 쓰기도 전에 이미 많은 시간과 노력이 들어가는 셈입니다.

<br>
</details>

<details>
<summary><b> 문제2. 중단한 응답은 그대로 잊힙니다</b></summary>
<br>
	
`작성 중` 신청서나 설문은 문항이 많고 답을 고민해야 하는 경우가 많아, 한 번에 끝내기 어려운 사람이 많습니다.
쓰다가 다른 일이 생겨 잠시 멈추면, 그 폼은 어디까지 썼는지도 알 수 없는 채로 잊히기 쉽습니다. 나중에 해야지 하고 미루다가 마감을 넘겨 끝내 제출하지 못하기도 합니다. 

결국 응답자는 참여할 기회를 잃고, 제작자는 받을 수 있었던 응답을 놓쳐 설문 참여율이 낮아집니다.

<br>
</details>

<details>
<summary><b> 문제3. 제출한 응답을 다시 찾기 번거롭습니다</b></summary>
<br>
	
`작성 후` 동아리 지원서나 행사 신청처럼 중요한 폼은 제출한 뒤에도 제대로 냈는지, 무엇을 적었는지 다시 확인하고 싶어집니다.
하지만 제출 확인 메일은 다른 메일에 묻히고, 폼 서비스에 따라 응답 사본이 오지 않기도 해서 시간이 지나면 내가 낸 답을 다시 찾기 어렵습니다. 

그래서 제출 전에 화면을 캡처하거나 답을 따로 복사해 저장해 두는 불필요한 작업을 하게 됩니다.

<br>
</details>

<details>
<summary><b> 문제4. 모인 응답을 정리하는 데 손이 많이 갑니다</b></summary>
<br>
	
`응답 수집 후` 폼을 만든 제작자도 응답이 모이고 나면 또 다른 일이 시작됩니다. 

응답이 많아질수록 응답 화면과 엑셀 시트를 오가며 필요한 응답을 찾고 정리해야 하고, "3학년인 소프트웨어학과 지원자가 몇 명인지"처럼 조건에 맞는 응답을 세려면 직접 걸러내야 합니다. 
주관식 답변은 하나하나 읽으며 비슷한 의견끼리 손으로 묶어야 합니다. 

그래서 응답을 모으고도 결과를 파악하기까지 많은 시간과 수작업이 필요합니다.

<br>
</details>

## 🚀 프로젝트 설명

응답자의 불편이 쌓이면 폼 작성 자체에 반감이 생겨, 응답을 미루거나 포기하게 됩니다. 그 결과 응답률이 떨어지고, 제작자는 필요한 데이터를 모으기 어려워집니다. Passform은 응답자의 불편을 줄이고, 제작자가 모인 응답을 쉽게 분석하도록 도와 이 문제를 해결하고자 합니다.

<details>
<summary><b>해결책 1. 받은 폼부터 제출한 응답까지 한곳에서 관리합니다</b></summary>

해결하는 문제: `문제 1` `문제 2` `문제 3`

- 공유 링크로 받은 Passform 폼을 '내 폼함'에 저장하고, 목록과 작성 상태를 한눈에 확인합니다.
- 작성하던 폼은 마감 전까지 '내 폼함'에서 이어 쓸 수 있습니다.
- 과거에 제출한 폼의 문항과 내 답은 '제출 내역'에서 바로 다시 볼 수 있습니다.

**→ 링크를 찾아다니거나 응답 사본을 따로 보관하는 번거로움을 줄이고, 폼 작성을 더 빨리 마칠 수 있습니다.**

<table>
<tr>
<td width="50%"><img src="docs/images/my_forms.png" alt="내 폼함 화면. 저장한 폼이 작성 중, 미제출, 제출함 상태와 마감 시각으로 보인다"></td>
<td width="50%"><img src="docs/images/my_responses.png" alt="제출 내역 화면. 왼쪽 목록에서 폼을 고르면 오른쪽에 제출 당시 문항과 답이 보인다"></td>
</tr>
<tr>
<td align="center"><b>내 폼함</b></td>
<td align="center"><b>제출 내역</b></td>
</tr>
</table>

</details>

<details>
<summary><b>해결책 2. 마감 알림으로 잊고 있던 폼을 다시 챙깁니다</b></summary>

해결하는 문제: `문제 2`

- '내 폼함'에 저장하고 아직 제출하지 않은 폼은 마감 24시간 전에 사이트 알림과 메일로 알려 줍니다.
- 알림을 확인하고 바로 폼 작성을 시작할 수 있습니다.

**→ 꼭 제출해야 하는 폼을 놓치지 않고 챙길 수 있습니다.**

<p align="center">
  <img src="docs/images/deadline_alert.png" alt="마감 알림 화면. 종 아이콘을 누르면 마감이 가까운 폼이 보인다" width="60%">
</p>

</details>

<details>
<summary><b>해결책 3. 제작자를 위한 AI 응답 분석을 제공합니다</b></summary>

해결하는 문제: `문제 4`

- "소프트웨어학과 지원자 몇 명?", "지원 동기 요약해줘"처럼 평소 쓰는 말로 물으면, AI가 질문을 해석해 조건에 맞는 응답 수나 요약을 근거와 함께 보여 줍니다.
- 문항별 통계부터 응답자 한 명 한 명의 응답까지 한곳에서 편하게 확인할 수 있습니다.

**→ 수많은 응답을 일일이 읽고 정리하지 않아도 결과를 빠르게 파악할 수 있습니다.**

<p align="center">
  <img src="docs/images/ai_analysis.png" alt="결과 대시보드 화면. 지원 동기 요약해줘라고 물으면 주제별 요약과 건수, 근거가 된 답이 보인다" width="85%">
</p>

</details>

<details>
<summary><b>추가 기능</b></summary>

| 대상 | 기능 | 설명 |
|:---:|---|---|
| <br>응답자 | **프로필 자동채우기** | 학교, 회사 등 상황별로 이름·전화번호·이메일 같은 정보를 프로필로 등록해 둡니다. 응답할 때 '내 정보로 채우기'를 눌러 반복 입력을 줄이고 더 빠르게 작성합니다. |
| <br>응답자 | **두 가지 응답 화면** | '한 질문씩'과 '전체 질문 보기' 중 편한 방식을 골라 응답합니다. 답에 따라 다음 질문이 달라지는 폼에서는 전체 질문 보기를 쓸 수 없습니다. |
| <br>제작자 | **빠른 모드와 기본 모드** | 빠른 모드는 목적과 대상에 맞는 추천 문항을 골라 폼을 금방 완성합니다. 기본 모드는 문항과 설정을 하나하나 직접 구성합니다. |

</details>

>  '내 폼함', 마감 알림, '제출 내역', 프로필 자동채우기는 로그인한 사용자에게, AI 응답 분석은 그 폼의 제작자에게만 제공됩니다. 전체 기능은 [사용자 가이드](#1-서비스-소개)에서 볼 수 있습니다. 화면 속 이름과 응답은 모두 지어낸 예시입니다.
>
> 2026-2학기 AJOU SOFTCON 심사 기간(행사일 2026-12-10)에는 홈의 '로그인 없이 체험'으로 Google 로그인 없이 제작자·응답자 기능을 써 볼 수 있었습니다. SOFTCON이 끝나 2026-12-12에 껐습니다.
>
> 이 저장소의 다른 문서(SPEC, ARCHITECTURE, 개인정보 처리방침 등)에 나오는 "공모전"은 2026-2학기 AJOU SOFTCON을 뜻합니다.

## 🧩 설계 및 구현

<details>
<summary><b>시스템 개요</b></summary>

<p align="center">
  <img src="docs/images/system_overview.png" alt="시스템 구성도. 응답자와 제작자가 브라우저로 Vercel의 React 화면에 접속하고, API는 AWS EC2의 Caddy와 Spring Boot를 거쳐 PostgreSQL, Google, OpenAI, Amazon S3, Gmail과 연결된다. GitHub은 Vercel과 EC2에 배포하고 GitHub Actions로 CI를 돌린다" width="75%">
</p>

</details>

<details>
<summary><b>기술 스택</b></summary>

| 구분 | 사용 기술 |
|---|---|
| 🖥️ 프론트엔드 | ![React 19](https://img.shields.io/badge/React%2019-61DAFB?style=flat-square&logo=react&logoColor=black) ![TypeScript 5](https://img.shields.io/badge/TypeScript%205-3178C6?style=flat-square&logo=typescript&logoColor=white) ![Vite 6](https://img.shields.io/badge/Vite%206-646CFF?style=flat-square&logo=vite&logoColor=white) ![Tailwind CSS 3](https://img.shields.io/badge/Tailwind%20CSS%203-06B6D4?style=flat-square&logo=tailwindcss&logoColor=white) |
| ⚙️ 백엔드 | ![Java 17](https://img.shields.io/badge/Java%2017-E76F00?style=flat-square&logo=openjdk&logoColor=white) ![Spring Boot 4](https://img.shields.io/badge/Spring%20Boot%204-6DB33F?style=flat-square&logo=springboot&logoColor=white) ![PostgreSQL](https://img.shields.io/badge/PostgreSQL-4169E1?style=flat-square&logo=postgresql&logoColor=white) |
| 🤖 AI | ![OpenAI API](https://img.shields.io/badge/OpenAI%20API-412991?style=flat-square) |
| ☁️ 배포·운영 | ![AWS EC2 · S3](https://img.shields.io/badge/AWS%20EC2%20·%20S3-FF9900?style=flat-square) ![Vercel](https://img.shields.io/badge/Vercel-000000?style=flat-square&logo=vercel&logoColor=white) ![Docker](https://img.shields.io/badge/Docker-2496ED?style=flat-square&logo=docker&logoColor=white) ![GitHub Actions](https://img.shields.io/badge/GitHub%20Actions-2088FF?style=flat-square&logo=githubactions&logoColor=white) |

</details>

📐 자세한 설계는 [아키텍처 설계서](docs/ARCHITECTURE.md)에 있습니다.

## 👥 팀 소개

| 이름 | 학과 | 학번 | 이메일 | 역할 |
|:---:|:---:|:---:|:---:|:---|
| <a href="https://github.com/ye-nni"><img src="https://github.com/ye-nni.png?size=160" width="80" alt="손예은 GitHub 프로필"></a><br><b>손예은</b> | 소프트웨어학과 | 202322087 | sohneun22@ajou.ac.kr | <b>폼 제작 · AI 탐색 · 배포</b><br>화면 기반과 디자인 체계<br>폼 빌더, 폼 저장·배포 API<br>내 폼함, 제출 내역, 마감 알림<br>AI 분석 API, 조건 매칭, 탐색 화면<br>서비스 배포, 추적 기록 |
| <a href="https://github.com/Psoyeon1117"><img src="https://github.com/Psoyeon1117.png?size=160" width="80" alt="박소연 GitHub 프로필"></a><br><b>박소연</b> | 소프트웨어학과 | 202321989 | namhui271@ajou.ac.kr | <b>폼 응답 · 결과 · AI 평가</b><br>DB 설계, Google 로그인<br>응답 화면, 자동 저장, 제출·수정<br>프로필 자동채우기, 파일 첨부<br>결과 통계, 내보내기, AI 요약<br>AI 평가 러너, 질의 보정 |

## 🤝 협업 방식

**📌 이슈 작성 → 🌿 브랜치 생성 → 💾 커밋 → 🔀 PR 리뷰·CI 확인 → ✅ main 병합**

아래 항목을 누르면 자세한 규칙을 볼 수 있습니다.

<details>
<summary><b>저장소 구조</b></summary>

```jsx
<팀-저장소>/
  AGENTS.md                          # 강의 4 — 도메인 용어집, 절대 규칙, 완료의 정의
  CLAUDE.md                          # 강의 4 — Claude Code에서 AGENTS.md의 공통 규칙을 불러오는 파일
  .claude/settings.json              # 강의 5 — Claude Code 도구 권한
  .claude/commands/                  # 강의 5 — 재사용 명령(check, golden)
  docs/
    research/interviews.md           # 강의 2 — 인터뷰 프로토콜과 로그
    ontology.yaml                    # 강의 2 — 미니 온톨로지
    ontology.md                      # 강의 2 — 미니 온톨로지 및 어휘
    PROBLEM.md                       # 강의 4 — 문제 정의서
    SPEC.md                          # 강의 4 — 제품 스펙(SDD)과 수용 기준(AC)
    spikes/<가설>.md                 # 강의 4 — 기술 타당성 스파이크
    ARCHITECTURE.md                  # 강의 6 — 아키텍처 설계서
    prompts/delegation_<기능>.md     # 강의 5 — 기능별 위임 프롬프트와 검증 루프 기록(첫 위임: condition_evaluator)
    success_results.md               # PROBLEM 5절 성공 지표 결과(최종 평가 집계)
    observation_tasks.md             # PROBLEM 5절 관찰 과업 진행안과 기록
  src/passform/schemas/form.schema.json     # 폼 정의 스키마(SPEC 3절의 정본)
  src/response_analysis/
    schemas/request_context.schema.json     # 강의 3 — 출력 스키마
    schemas/analyze_response.schema.json    # 분석 응답 스키마
    prompts/parse_query.md           # 강의 3 — 파싱 프롬프트
    prompts/match_conditions.md      # 조건 매칭(LLM 매처) 프롬프트
    prompts/summarize.md             # 강의 6 — 요약문 생성 프롬프트
    prompts/select_themes.md         # 주제 정하기 프롬프트(주제 분류 1단계, 개선 회차 R4)
    prompts/classify_themes.md       # 강의 6 — 주제 분류 프롬프트(2단계: 정한 주제나 기타로 라벨)
  src/main/java/com/opinio/passform/        # 백엔드 구현 코드(Spring Boot)
  src/main/java/com/opinio/passform/llm/    # 강의 6 — 도구 구현(파서·조건 매처·주제 분류·요약·임베딩 클라이언트)
  frontend/src/                      # 프론트엔드 구현 코드(React)
  config/rag.yaml                    # 강의 6 — RAG 설정(요약 근거 검색)
  logs/trace.jsonl                   # 강의 90 — AI 결과 탐색 추적 기록(팀 시나리오 실행분, 사용자 가이드 10절)
  tests/
    harness/golden_cases.yaml        # 강의 5 — 골든 케이스(데이터)
    java/com/opinio/passform/golden/        # 강의 5 — 골든 테스트(JUnit, Gradle 테스트 소스 경로로 등록)
      AccessGoldenTest.java
      AnalysisGoldenTest.java
      ConditionEvaluatorGoldenTest.java
      FormGoldenTest.java
      SubmissionGoldenTest.java
      SummaryGoldenTest.java
  evals/
    evalset.jsonl                    # 강의 7 — 평가 데이터셋
    EVAL_DESIGN.md                   # 강의 7 — evals 설계
    judge_prompt.md                  # 강의 7 — judge 프롬프트
    README.md                        # 강의 7 — 러너 사용법·라벨 절차
    java/com/opinio/passform/evals/  # 강의 7 — 러너 코드. 강의 표준 경로 evals/run_evals.py 대신 Java로 구현(백엔드 서비스를 직접 실행하기 위해)
      EvalsMain.java                 #   러너 진입점. 실행은 ./gradlew evals(build·test에는 포함되지 않음)
      CallRecorder·Fixture·Grader·Json·Judge·Labels·MatchingEval.java   #   LLM 호출 기록·재생, 모의 저장소, 채점, judge, 라벨, 조건 매칭 평가
    fixtures/                        # 강의 7 — evals 전용 폼·응답
    results/<YYYY-MM-DDTHHMM>.json   # 강의 7 — 측정 기록(실행마다)
    results/history.csv              # 강의 7 — 실행 이력(judge 일치율은 이 파일의 열이 아니라 아래 judge_agreement 파일에 있음)
    results/judge_agreement_<run_id>.json  # 강의 7 — judge와 사람 라벨(judge_labels.jsonl)의 기준별 일치율
    results/labels/                  # 강의 7 — 사람 라벨 시트(judge 라벨·주제 라벨, 합의본은 *_consensus.csv)
    judge_labels.jsonl               # 강의 7 — judge 검증용 사람 라벨
    theme_labels.jsonl               # 강의 7 — 주제 분류 정확도용 사람 라벨
    stored/2026-11-17T0651/          # 강의 7 — 베이스라인 3회차의 LLM 요청·응답 저장본(stored 재현용)
    stored/2026-12-07T1939/          # 강의 90 — 개선 회차 R4 1회차 저장본(주제 분류 정확도 측정 회차). 다른 run은 올리지 않음
  data/seed/                         # 예시 데이터이자 골든 테스트 fixture
  load/                              # AC34 부하 시험 스크립트와 측정 요약
```
</details>

<details>
<summary><b>커밋 규칙</b></summary>

```jsx
{tag}: {Message} ({issueNum})

ex) feat: 예약 Dto 수정 (#31)
```

| 태그(tag) | **의미** | **사용 예시** |
| --- | --- | --- |
| feat | 새로운 기능 추가 | `feat: 카카오 로그인 기능 구현` |
| fix | 버그 수정 | `fix: 메인 페이지 결제 버튼 클릭 오류 수정` |
| docs | 문서 수정 (README 등) | `docs: README에 프로젝트 설치 방법 추가` |
| style | 코드 포맷팅, 세미콜론 누락 등 (코드 로직 변경 없음) | `style: 로그인 컴포넌트 들여쓰기 수정` |
| **refactor** | 코드 리팩토링 (기능 변경 없이 코드 구조 개선) | `refactor: 중복 코드 함수화 처리` |
| **chore** | 빌드 업무, 패키지 매니저 설정, 기타 잡동사니 | `chore: package.json 라이브러리 추가` |
- 커밋 메시지는 **한글로** 작성 (50자 이내)
- 파일명, 디렉토리명은 **커밋 메시지에 작성 금지**
- `:` 뒤에만 스페이스 있음 → `feat: 메시지`
- 예외 — 강의 90 개선 회차 커밋: 제목을 `R<번호> | 대상: <케이스 id> | 가설: <한 문장>`으로 쓰고 evals 러너 `--change`에 같은 문자열을 넣는다(태그·이슈 번호·50자 제한 예외). 기각한 회차는 `git revert <수정 커밋>`으로 되돌리고 되돌림 커밋 본문에 판정 근거를 적는다.
</details>

<details>
<summary><b>이슈 작성 규칙</b></summary>

### **제목 형식**

```
[{tag}] {issue title}

ex) [feat] 로그인 기능 개발
```

### **템플릿 예시**

```
---
title: issue_template_feature
about: 기능개발 시 이슈 템플릿
tag: "[feat]"
---

## 🤔 기능 설명
> 추가/수정하려는 기능에 대해 간결하게 설명해주세요
예시:
	[1] 구현할 기능 1
	[2] 구현할 기능 2

## 💻 작업 상세 내용
- [TODO]
- 기능 관련해서 필요한 작업

## 참고할 수 있는 자료 (선택)
```
</details>

<details>
<summary><b>풀 리퀘스트 규칙</b></summary>

### PR 제목 규칙

```jsx
[{tag}] PR 한 줄 제목 (#이슈번호)
ex) [feat] 카카오 소셜 로그인 기능 구현 (#12)
```

### PR 본문 내용

```jsx
## 📌 관련 이슈
ex) #12

## 📝 작업 내용
- [ ] 주요 변경 사항 1
- [ ] 주요 변경 사항 2

## 📸 스크린샷 (선택)
<!-- UI 변경 사항이나 결과 화면이 있다면 첨부해주세요 -->

## 💬 리뷰어에게 전달할 내용
<!-- 집중해서 봐주었으면 하는 부분이나 논의하고 싶은 내용을 자유롭게 작성해주세요 -->
```
</details>

<details>
<summary><b>브랜치 규칙</b></summary>

```jsx
{tag}/{작업내용}
ex) feat/login
```

**주요 브랜치 종류 (Branch Strategy)**

- **`main` (또는 `master`):** **최종 완제품 브랜치.** 버그 없이 완전히 작동하는 대표 코드만 존재하며, 여기서 직접 작업하거나 `git push`하는 것은 금지합니다(사소한 변경 규칙의 예외 제외).
- **`{tag}/...` (작업 브랜치):** **각자의 작업실**입니다. 기본은 최신 `main`에서 새 브랜치를 만들고, 아직 머지되지 않은 다른 작업이 필요하면 그 브랜치에서 만들 수 있습니다. 머지된 브랜치에서 추가 수정을 이어 갈 때는 먼저 최신 `main`을 받아온 뒤 작업합니다.
</details>

<details>
<summary><b>사소한 변경 규칙</b></summary>

- 문서의 오타·띄어쓰기·깨진 링크 수정은 이슈·PR 없이 `main`에 바로 push해도 됩니다. 커밋은 `docs: 오타 수정`처럼 남깁니다.
- 경로·표현처럼 내용이 조금 바뀌는 문서 수정은 이슈 없이 PR로 올립니다. 커밋 메시지와 PR 제목의 `(#이슈번호)`는 생략합니다.
- 단, 판정에 쓰이는 값(골든 케이스 기대값, 스키마의 enum·필수 항목, 임계값)과 프롬프트 본문은 오타라도 PR로 올립니다.
</details>

<details>
<summary><h2>사용자 가이드</h2></summary>

처음 Passform을 쓰는 사람이 **응답자**와 **제작자** 두 역할로 핵심 기능을 직접 해 볼 수 있게 정리했습니다. 배포 주소에서 바로 해 보려면 1~7절을, 내 PC에서 띄워 보려면 8절을 보세요.

> ⚠️ **실제 개인정보를 넣지 마세요.** 체험용 폼에는 `김예시`, `010-0000-0000`, `test@example.com`처럼 지어낸 이름과 가짜 연락처를 쓰세요. 실제 이름·학번·전화번호·주소를 넣으면 그 폼의 제작자가 볼 수 있습니다.

<details>
<summary><h3>1. 서비스 소개</h3></summary>

| 항목 | 내용 |
|---|---|
| 팀 | 2팀 · Opinio(오피니오) |
| 서비스 | Passform — 응답자 중심의 통합 폼 서비스 |
| 대상 사용자 | 학교·동아리·단체 활동에서 신청·설문 폼에 반복해서 응답하는 대학생(응답자), 그런 폼을 만들어 응답을 모으는 대학생 운영진(제작자) |
| 해결하려는 문제 | 응답자는 여러 폼의 마감과 작성 중인 답, 제출한 답을 따로 챙기기 어렵습니다. 제작자는 모인 응답을 응답 화면과 엑셀 사이를 오가며 손으로 정리합니다. |

계정은 하나이고 누구나 같은 화면을 씁니다. 같은 사람이 폼을 만들기도 하고 응답하기도 합니다.

**이번 MVP의 핵심 기능**

- 응답: 로그인 없이 공유 링크로 응답, 한 질문씩·전체 질문 보기, 작성 중 자동 저장(로그인하면 계정에, 아니면 이 브라우저에), 개인정보 수집·이용 동의 후 제출
- 내 폼함·제출 내역(로그인): 응답 중인 폼과 제출한 폼을 한곳에서 보고(탭: 전체·작성 중·미제출·마감됨, 정렬 변경), 제출한 답을 다시 보기. 제작자가 허용한 폼은 제출 후 수정·취소
- 마감 알림(로그인): 내 폼함에 저장하고 아직 제출하지 않은 폼은 마감 24시간 전에 사이트 알림과 메일로 한 번 알림. 오른쪽 위 사용자명을 눌러 끄기
- 내 프로필과 자동채우기(로그인): 프로필을 여러 개 저장해 두고, 제작자가 본인 정보라고 표시한 문항에서 "내 정보로 채우기"
- 파일 첨부: 제작자는 폼 설명·문항에 파일을 붙이고, 응답자는 제작자가 기본 모드에서 "응답자 파일 첨부 허용"을 켠 문항에만 "파일 첨부"로 파일을 올립니다(문항별 25MB, 제작자 저장 공간 500MB). 제작자는 "내가 만든 폼"의 "삭제" 메뉴에서 응답 전체 삭제·응답 첨부 전체 삭제·폼 삭제를 할 수 있습니다. 배포 주소에서는 바로 되고, 로컬 실행에서는 S3 버킷을 설정해야 합니다(8절 4-1). (AC63~AC67, AC70)
- 폼 만들기(로그인): 섹션·문항 추가, 문항 유형 5종(단답형·장문형·단일 선택·복수 선택·드롭다운), 입력 형식, 최대 글자 수, 조건분기, 미리보기, 분기 흐름 보기, 마감·선착순 인원·수정/취소 허용·AI 요약 설정, 배포 전 초안 자동 저장, 배포와 공유 링크·QR, 폼 복제
- 결과 대시보드(그 폼의 제작자만): 전체 응답 수, 문항·선택지 통계(통합 보기·버전별 보기), 응답별 보기, 단답·장문 답 목록, 내보내기(JSON·YAML·CSV)
- AI 결과 탐색(그 폼의 제작자만): 결과 화면 오른쪽 "탐색 도우미"에 평소 쓰는 말로 물으면 조건에 맞는 응답 수, 요약과 근거 발췌를 보여 줍니다. 확정할 수 없는 질문은 추측하지 않고 되묻습니다.

</details>

<details>
<summary><h3>2. 접속과 계정</h3></summary>

| 항목 | 내용 |
|---|---|
| 접속 주소 | https://app.passform.kr |
| 백엔드 상태 확인 | https://api.passform.kr/health → `{"status":"ok"}` |
| 저장소 | https://github.com/OpinioHQ/Passform (브랜치 `main`) |
| 예시 폼 | https://app.passform.kr/f/w61wO7cxg4RUuBsupjq7Aw |
| 지원 환경 | 데스크톱 Chrome·Edge 최신 버전. 응답은 휴대폰 Safari에서도 됩니다. 설치할 것은 없습니다. |
| 계정 | 본인 Google 계정으로 로그인합니다. 테스트 계정은 따로 주지 않습니다. |
| 개인정보처리방침 | https://app.passform.kr/privacy.html (홈 화면 맨 아래 링크) |

- **응답만 할 때는 로그인이 필요 없습니다.** 공유 링크를 열고 바로 답하면 됩니다.
- 내 폼함, 제출 내역, 내 프로필, 폼 만들기, 결과 보기에는 로그인이 필요합니다. 화면 오른쪽 위 "로그인" → "Google로 로그인"을 누르세요.
- 로그인하면 Passform 첫 화면으로 돌아옵니다. 응답하던 폼이 있었다면 그 링크를 다시 여세요.

</details>

<details>
<summary><h3>3. 전체 흐름</h3></summary>

| 역할 | 체험 목표 | 필요한 것 |
|---|---|---|
| 응답자 | 예시 폼에 응답하고, 내 폼함과 제출 내역에서 다시 확인한다 | 브라우저(로그인은 선택) |
| 제작자 | 내 폼을 만들어 배포하고, 모인 응답을 결과 화면과 AI 결과 탐색으로 확인한다 | Google 계정, 시크릿 창이나 친구(응답 넣기용) |

</details>

<details>
<summary><h3>4. 체험 1 응답자</h3></summary>

**가정:** 게임 동아리에 지원하려는 학생입니다. 운영진이 보낸 지원서 링크(2절의 예시 폼 "2026 게임 동아리 지원 신청")로 지원서를 냅니다.

**예시 답** (그대로 써도 됩니다) — 예시 폼은 학년에 따라 다음 섹션이 갈립니다. 1·2학년은 "1, 2학년만 답변", 3학년 이상은 "3학년 이상 답변" 섹션으로 갑니다.

| 섹션 | 문항 | 예시 답 A (2학년) | 예시 답 B (3학년) |
|---|---|---|---|
| 개인정보 | 이름 | 김예시 | 이예시 |
| | 학과 | 소프트웨어학과 | 경영학과 |
| | 이메일 | test-a@example.com | test-b@example.com |
| | 휴대폰번호 | 010-0000-0000 | 010-0000-0001 |
| | 학번 | 202600001 | 202500002 |
| | 학년 | 2학년 | 3학년 |
| 1, 2학년만 답변 | 지원 동기 | 직접 만든 게임을 친구들과 같이 해 보고 싶어서 지원했습니다. | (이 섹션으로 가지 않음) |
| | 좋아하는 게임 | 퍼즐 게임과 리듬 게임을 좋아합니다. | (이 섹션으로 가지 않음) |
| 3학년 이상 답변 | 관심 분야 | (이 섹션으로 가지 않음) | 게임 기획과 레벨 디자인 |
| | 사용 가능한 게임개발 툴 | (이 섹션으로 가지 않음) | Unity, Godot |

**A. 로그인 없이 응답하기**

| 누르는 것 | 보이는 것 |
|---|---|
| 2절의 예시 폼 링크를 연다 | 폼 제목·설명·마감과 "시작하기" 버튼. 오른쪽 "작성 진행"에 "시작 전"이 보입니다. |
| "시작하기" | 첫 질문. "작성 진행"에 지금 위치(섹션·문항)가 보이고, 남은 분량을 셀 수 있으면 "남은 섹션 n개 · 남은 문항 n개"도 보입니다. 분기 때문에 남은 분량이 답에 따라 달라지면 위치만 보입니다. (AC60) |
| 답을 쓰고 "다음" | 다음 질문. 필수 문항을 비우거나 이메일·휴대폰번호 형식이 틀리면 그 문항 아래에 이유가 보입니다. |
| "학년"을 고르고 "다음" | 고른 학년에 맞는 섹션의 첫 질문. 학년을 고르기 전에는 남은 분량이 답에 따라 달라지므로 "작성 진행"에 위치만 보입니다. (AC60) |
| 참고: "전체 질문 보기" | 분기가 없는 폼에서만 한 페이지에 모든 질문을 보도록 바꿀 수 있습니다. 예시 폼은 분기가 있어 한 질문씩만 됩니다. |
| 답을 쓰는 중 | "이 브라우저에 저장됨". 창을 닫았다가 같은 브라우저로 다시 열면 이어 쓸 수 있습니다. |
| 마지막에 "개인정보 수집·이용에 동의합니다 (필수)"를 체크 | 동의하지 않으면 제출되지 않습니다. 각 문구 옆 "내용 보기"로 수집 항목·목적·보유 기간을 볼 수 있습니다. |
| (선택) "AI 요약을 위한 외부 전송에 동의합니다 (선택)"를 체크 | 체크하지 않아도 제출됩니다. 체크한 응답만 제작자의 AI 요약에 쓰입니다. |
| "답변 제출" | "제출 완료" 표시와 "응답을 제출했어요" 화면 |

**B. 로그인하고 응답하기** — 내 폼함과 제출 내역까지 봅니다.

| 누르는 것 | 보이는 것 |
|---|---|
| 오른쪽 위 "로그인" → "Google로 로그인" | Google 계정 선택 뒤 Passform 첫 화면. 오른쪽 위에 내 이름이 보입니다. |
| 예시 폼 링크를 다시 연다 | 응답 화면에 "내 폼함에 저장" 버튼. 로그인 전에 이 브라우저에서 쓰던 답이 있으면 이어 쓸지 묻습니다. |
| "내 폼함에 저장" | "내 폼함에 저장했어요". 답을 쓰기 시작해도 내 폼함에 들어갑니다. |
| 답을 쓰고 동의 후 "답변 제출" | "응답을 제출했어요" |
| 위 메뉴 "내 폼함" | 예시 폼이 "제출함" 표시와 함께 "전체" 탭에 보입니다. 정렬을 바꾸거나 폼 이름으로 검색할 수 있습니다. |
| 위 메뉴 "제출 내역" | "제출 내역" 화면. 목록에서 폼을 고르면 제출 당시 문항과 내 답이 보입니다. 목록은 정렬을 바꾸거나 폼 이름으로 검색할 수 있습니다. |
| (제작자가 허용한 폼만) "답변 수정" | 제출한 답을 고쳐 "수정 저장" → "답변을 수정했어요" |

**C. QR로 휴대폰에서 응답하기** — 휴대폰 카메라로 폼의 QR을 찍거나 예시 폼 링크를 휴대폰에서 열면 같은 응답 화면이 열립니다. QR은 폼을 만든 사람이 빌더나 "내가 만든 폼"의 "QR 보기"로 띄워 줍니다(5절). 답을 쓰는 방법은 A·B와 같습니다.

> 마감 알림: 마감이 24시간 안으로 남은 폼을 내 폼함에 저장하고 제출하지 않으면, 몇 분 안에 오른쪽 위 종 아이콘에 안 읽은 알림 수가 보이고 로그인한 Google 메일로 "[Passform] 마감 24시간 전: (폼 제목)" 메일이 한 번 옵니다. 알림을 누르면 그 폼이 열립니다. 오른쪽 위 사용자명을 누르면 펼쳐지는 메뉴에서 "마감 하루 전 알림"을 끄거나 로그아웃할 수 있습니다. (AC18)

> 내 프로필(위 메뉴 "내 프로필")에 예시 정보를 저장해 두면, 제작자가 본인 정보라고 표시한 문항에서 "내 정보로 채우기"로 값을 채울 수 있습니다. 채운 값은 제출 전에 확인하고 고칠 수 있습니다. (AC4, AC6)

</details>

<details>
<summary><h3>5. 체험 2 제작자</h3></summary>

**가정:** 동아리 운영진입니다. 지원서를 만들어 돌리고, 모인 지원서를 확인합니다.

> 결과 대시보드와 AI 결과 탐색은 **그 폼을 만든 사람만** 볼 수 있습니다. 다른 사람의 폼 결과 주소를 열면 "이 폼을 만든 사람만 볼 수 있어요."가 보입니다.

**A. 폼 만들기와 배포**

| 누르는 것 | 보이는 것 |
|---|---|
| Google로 로그인 → 위 메뉴 "내가 만든 폼" | 내가 만든 폼 목록(처음에는 "아직 만든 폼이 없어요."). 정렬을 바꾸거나 폼 이름으로 검색할 수 있습니다. |
| "새 폼 만들기" → "기본 모드" | 폼 편집 화면. 제목·설명 칸과 빈 섹션 하나. 배포 전 초안은 입력을 멈추면 자동으로 저장되고 "저장됨"이 보입니다. |
| 폼 제목에 `○○ 동아리 지원서`를 쓰고 "문항 추가" | 문항 카드. 문구, 문항 유형, 입력 형식, 필수 여부를 정합니다. 아래 "만들어 볼 문항" 표대로 만들어 보세요. AI 결과 탐색으로 건수를 세려면 학과처럼 조건이 될 문항을 선택형으로 둡니다. |
| 파일을 받을 문항(예: 포트폴리오)에서 "응답자 파일 첨부 허용" 체크 | 체크한 문항에만 응답 화면의 "파일 첨부" 버튼이 생깁니다. 새 문항은 꺼져 있고, 빠른 모드에는 이 체크칸이 없습니다. |
| "폼 설정"에서 "AI 요약 사용" 체크 | AI 요약을 쓰려면 **첫 배포 전에** 켜야 합니다. 배포 뒤에는 바꿀 수 없습니다. 필요하면 "제출 후 수정 허용"·"제출 취소 허용"도 체크합니다. 개인정보 동의서는 기본 템플릿이 골라져 있습니다. |
| "미리보기" | 응답자가 보는 화면. 미리보기에서는 제출되지 않습니다. |
| "배포" | "배포했어요 · 폼 버전 1". "폼 설정"에 공유 링크와 "링크 복사"가 생깁니다. |
| "QR 보기" | 공유 링크를 담은 QR. "PNG 내려받기"로 이미지를 받을 수 있습니다. "내가 만든 폼" 목록의 공유 링크 옆에도 있습니다. |
| (빠른 모드로) "새 폼 만들기" → "빠른 모드" | 목적(신청·설문조사·예약·퀴즈)과 대상(고등학생·대학생·직장인·누구나) → 제목·설명 → 추천 문항(이름·휴대폰 번호·생년월일은 늘 추천) 체크 → 폼 미리보기("폼 직접 편집"으로 고치기·직접 질문 추가) → 설정·배포. 휴대폰에서도 됩니다. 만든 폼은 기본 모드에서도 똑같이 열립니다. |
| 배포 뒤 문항을 고쳤다면 "변경 저장" | 배포한 폼은 자동 저장되지 않습니다. "변경 저장"을 눌러야 응답자 화면에 반영됩니다. |

**만들어 볼 문항** (5절 C의 예시 질문은 이 문항 기준입니다)

| 문항 | 유형 | 선택지·입력 형식 |
|---|---|---|
| 이름 | 단답형 | 입력 형식 "이름" |
| 학과 | 단일 선택 | 소프트웨어학과, 경영학과, 기타 |
| 학년 | 단일 선택 | 1학년, 2학년, 3학년, 4학년 |
| 연락 이메일 | 단답형 | 입력 형식 "이메일" |
| 지원 분야 | 단일 선택 | 개발, 홍보, 기획 |
| 면접 가능 시간 | 복수 선택 | 평일 오후, 평일 저녁, 주말 오후 |
| 지원 동기 | 장문형 | |
| 동아리에 바라는 점 | 장문형 | |

**B. 응답 넣기** — 공유 링크를 시크릿 창에서 열거나, QR을 휴대폰으로 찍거나, 친구에게 보내 3건 이상 응답합니다. 6절의 예시 답 A·B·C를 섞어 쓰고, AI 요약을 보려면 선택 동의도 체크하세요.

**C. 결과와 AI 결과 탐색**

| 누르는 것 | 보이는 것 |
|---|---|
| "내가 만든 폼" → 내 폼의 "결과 보기" | "결과 대시보드". 위에 "전체 응답 N건", 문항별 선택지 통계와 단답·장문 답 목록. "통합 보기", 버전 탭, "응답별 보기"를 오갈 수 있습니다. |
| 오른쪽 "탐색 도우미" 입력칸에 질문을 쓰고 보내기(→) | 도우미 말풍선 뒤, 대시보드 위에 "AI 탐색 결과"가 뜹니다. |
| 입력칸 아래 버튼 | 이 폼에서 물을 수 있는 질문 모음입니다. 누르면 글로 쓰지 않고 바로 묻습니다. |

**예시 질문** (A의 "만들어 볼 문항" 기준, 문항을 다르게 만들었다면 문항 이름에 맞게 바꾸세요)

| 질문 | 기대 결과 |
|---|---|
| 소프트웨어학과 지원자 몇 명? | 말풍선 "조건에 맞는 응답 N건을 찾았어요." 결과의 "연결 결과"에 어느 문항·선택지로 찾았는지 "조건 → 문항: 선택지, 폼 버전" 형태의 글머리 목록으로 보입니다. 6절의 예시 답 A·B·C를 한 건씩만 넣었다면 2건(A, C)입니다. (AC23, AC78) |
| 전체 응답 요약해줘 | 말풍선 "요약을 만들었어요." 문항마다 카드가 나옵니다. 장문·단답 문항은 **주제 요약 카드**로 "응답 N건 중 M건으로 요약" 한 줄, 주제별 요약과 주제마다 응답 개수, 근거가 된 답 발췌가 보이고, 일부만 썼으면 옆 "?"를 눌러 뺀 이유(AI 요약 미동의, 빈 답 등)를 봅니다. 선택형 문항은 **선택지 통계 카드**로 선택지별 건수만 보입니다. (AC86~AC88, AC91) |
| 지원 동기 요약해줘 | 지원 동기 문항만 모은 요약 카드("응답 N건 중 M건으로 요약")와 주제별 요약·근거 (AC86, AC88) |
| 프로젝트 경험을 쌓고 싶다는 의견 요약해줘 | "'프로젝트 경험을 쌓고 싶다'에 대한 의견" 카드에 그 의견에 해당하는 답만 모은 요약과 근거(이 유형은 개수를 보이지 않습니다) (AC89) |
| 소프트웨어학과 지원 동기 요약해줘 | 소프트웨어학과 응답의 지원 동기만 요약 (AC86) |

결과 화면에서는 응답을 "응답 1", "응답 2", 폼 버전을 "폼 버전 1"처럼 부르고, 문항은 문구로 보여 줍니다. 일부 응답만 확인할 수 있었으면 그 사실이 항상 보이고, 이유는 옆의 "?"를 누르면 보입니다. "이 결과 내보내기"를 누르면 그 결과만 파일로 받을 수 있습니다.

</details>

<details>
<summary><h3>6. 기대 결과와 확인 방법</h3></summary>

**정상이면 이렇게 됩니다**

- 응답자: "응답을 제출했어요" 화면이 뜨고, 로그인했다면 "내 폼함"에 그 폼이 "제출함"으로, "제출 내역"에 제출한 답이 보입니다. (AC15, AC17)
- 제작자: "결과 대시보드"의 "전체 응답 N건"이 넣은 응답 수와 같고, 선택지 통계가 넣은 답과 맞습니다. (AC19, AC20)
- AI 결과 탐색: "소프트웨어학과 지원자 몇 명?"의 건수가 대시보드의 학과 통계에서 소프트웨어학과 수와 같습니다. 요약의 근거 발췌가 실제로 넣은 답에서 나왔고, AI 요약에 동의하지 않은 응답은 요약에서 빠졌다고 안내됩니다. (AC78, AC88, AC91)

**최종 확인:** 제작자로 결과 대시보드의 "내보내기" → CSV → "파일 받기"로 받아 열면 넣은 응답이 한 줄씩 들어 있습니다. (AC48)

**제작자 체험용 예시 답** (5절 A의 "만들어 볼 문항"으로 만든 폼에 넣습니다)

| 문항 | 예시 답 A | 예시 답 B | 예시 답 C |
|---|---|---|---|
| 이름 | 김예시 | 이예시 | 박예시 |
| 학과 | 소프트웨어학과 | 경영학과 | 소프트웨어학과 |
| 학년 | 2학년 | 3학년 | 1학년 |
| 연락 이메일 | test-a@example.com | test-b@example.com | test-c@example.com |
| 지원 분야 | 개발 | 홍보 | 기획 |
| 면접 가능 시간 | 평일 저녁, 주말 오후 | 평일 오후 | 주말 오후 |
| 지원 동기 | 팀 프로젝트로 실제 서비스를 만들어 보고 싶어서 지원했습니다. | 동아리 행사를 알리는 홍보물을 직접 만들어 보고 싶습니다. | 프로젝트 경험을 쌓고 기획 역량을 키우고 싶습니다. |
| 동아리에 바라는 점 | 스터디 일정을 미리 알려 주시면 좋겠습니다. | (비워 둠) | 면접 시간을 미리 알려 주세요. |

**다른 입력으로 다시 해 보기**

- A로 먼저 응답하고 B·C로 더 응답한 뒤 같은 질문을 다시 해서 건수와 요약이 바뀌는지 봅니다.
- 다른 질문: "경영학과 지원자 몇 명?", "동아리에 바라는 점 요약해줘", "경영학과 지원 동기 요약해줘", "면접 시간을 알려 달라는 의견 요약해줘" (AC78, AC86, AC89)
- AI 요약 선택 동의를 하지 않은 응답을 하나 넣고 요약을 다시 물으면, 그 응답이 요약에서 빠졌다는 안내가 보입니다. (AC91)
- 다른 폼으로: "내가 만든 폼"에서 만든 폼의 "복제"를 누르면 복사본의 편집 화면이 열립니다. 문항이나 설정을 바꿔 다시 배포해 봅니다. (AC38, AC40)

</details>

<details>
<summary><h3>7. 제한과 알려진 오류</h3></summary>

**아직 없는 기능**

- 송금 링크는 MVP에서 뺐습니다. 새 폼에 넣을 수 없습니다.

**알아 둘 점**

- 로그인 없이 쓰던 답은 **그 브라우저에만** 남습니다. 다른 브라우저·기기에서는 이어 쓸 수 없고, 브라우저 저장 데이터를 지우면 사라집니다.
- AI 요약은 "AI 요약 사용"을 켜고 배포한 폼에서, AI 요약에 동의한 응답만 씁니다. 동의한 응답이 없으면 요약하지 않았다고 안내합니다.
- "가장 많이 나온 의견은?" 같은 빈도 질문은 요약 대신 되물을 수 있습니다. 이때는 "○○ 요약해줘"처럼 문항이나 의견을 정해 다시 물어 주세요.
- 이름·연락처·이메일처럼 개인정보 문항의 답은 AI에 보내지 않고, 다른 답 속 전화번호·이메일은 가린 뒤 보냅니다. 그래서 요약에는 이런 값이 나오지 않습니다.
- 마감이 지났거나 선착순 인원이 찬 폼은 열리지 않고 마감 안내가 보입니다.
- 로그인은 12시간 동안 쓰지 않거나 로그인한 지 24시간이 지나면 끝납니다. 이때는 다시 로그인합니다.

**문제가 생기면**

| 증상 | 해결 |
|---|---|
| 내 폼함·제출 내역에서 로그인하라고 나온다 | 화면의 "Google로 로그인"(또는 오른쪽 위 "로그인")으로 로그인한 뒤 다시 엽니다. |
| "로그인하지 못했습니다" | 다시 시도합니다. 계속되면 다른 Google 계정이나 시크릿 창으로 해 봅니다. |
| "열어 둔 폼이 최신이 아니라 제출하지 않았어요" | 응답 중에 제작자가 폼을 바꿨습니다. "최신 폼 다시 열기"를 눌러 처음부터 응답합니다. |
| 탐색 도우미가 "AI 분석을 지금 쓸 수 없어요" | 잠시 뒤 다시 묻습니다. 로컬 실행이면 OpenAI 키가 없는 경우입니다(8절). |
| 결과 화면이 "이 폼을 만든 사람만 볼 수 있어요." | 폼을 만든 계정으로 로그인했는지 확인합니다. |

</details>

<details>
<summary><h3>8. 로컬에서 직접 실행하기</h3></summary>

배포 주소 대신 내 PC에서 띄우는 방법입니다. 로컬 DB는 비어 있어서 예시 폼이 없으니, 로그인한 뒤 5절대로 직접 폼을 만들어 체험합니다(`data/seed/`는 테스트용 데이터라 DB에 넣지 않습니다).

**필요한 도구:** Git, JDK 17 이상, Node.js 20 이상, Docker(Docker Desktop)

**1) 저장소 받기**

```bash
git clone https://github.com/OpinioHQ/Passform.git
cd Passform
```

**2) 환경 파일 만들기** — 저장소 루트에서 `.env.example`을 `.env`로 복사하고 `DB_PASSWORD=`에 로컬용 아무 비밀번호를 넣습니다. `.env`는 커밋하지 않습니다.

```bash
cp .env.example .env              # Windows PowerShell: Copy-Item .env.example .env
```

**3) Google 로그인 준비** — 로그인과 폼 만들기에 필요합니다. 없어도 앱은 뜨지만 로그인만 실패합니다.

1. [Google Cloud Console](https://console.cloud.google.com/)에서 OAuth 동의 화면을 만들고(테스트 모드면 내 계정을 테스트 사용자로 추가), "OAuth 클라이언트 ID"를 "웹 애플리케이션"으로 만듭니다.
2. 승인된 리디렉션 URI에 `http://localhost:8080/login/oauth2/code/google`을 넣습니다.
3. 받은 값을 백엔드를 띄울 터미널의 OS 환경변수로 넣습니다(또는 `.env`의 `GOOGLE_CLIENT_ID`·`GOOGLE_CLIENT_SECRET` 줄 앞 `#`을 지우고 값을 넣습니다. 값을 비운 채 `#`만 지우면 앱이 뜨지 않습니다).

**4) OpenAI 키(선택)** — AI 결과 탐색에만 쓰입니다. 본인 OpenAI 키를 OS 환경변수 `OPENAI_API_KEY`로만 넣고 `.env`나 저장소에는 넣지 않습니다. 키가 없어도 앱·빌드·테스트는 동작하고, 탐색 도우미에 물을 때만 "AI 분석을 지금 쓸 수 없어요" 안내가 나옵니다.

```bash
# macOS/Linux (bash)
export GOOGLE_CLIENT_ID=...  GOOGLE_CLIENT_SECRET=...  OPENAI_API_KEY=...
```

```powershell
# Windows PowerShell (이 창에서만 유지됩니다)
$env:GOOGLE_CLIENT_ID = "..."; $env:GOOGLE_CLIENT_SECRET = "..."; $env:OPENAI_API_KEY = "..."
```

**4-1) 파일 첨부용 S3 버킷(선택)** — 폼 설명·문항 첨부와 응답자 파일 업로드를 시험할 때만 필요합니다. 없어도 앱은 뜨고, 파일 기능(첨부 추가·열기·업로드)만 503 오류로 실패합니다.

1. 본인 AWS 계정에 S3 버킷을 만듭니다.
2. `.env`의 `# S3_BUCKET=` 줄 앞 `#`을 지우고 버킷 이름을 넣습니다. 리전이 서울(`ap-northeast-2`)이 아니면 `S3_REGION`도 같은 방식으로 넣습니다.
3. AWS 자격 증명은 `.env`나 저장소에 넣지 않습니다. 백엔드를 띄울 터미널의 OS 환경변수(`AWS_ACCESS_KEY_ID`·`AWS_SECRET_ACCESS_KEY`)나 `~/.aws` 프로필로만 둡니다. 그 자격 증명에는 이 버킷의 읽기·쓰기·삭제 권한이 있어야 합니다.

**5) DB 띄우기** — 저장소 루트에서

```bash
docker compose up -d db
```

**6) 백엔드 띄우기** — 3)·4)(첨부를 시험하면 4-1)도)의 환경변수를 넣은 같은 터미널에서. 첫 실행 때 DB 테이블이 자동으로 만들어집니다.

```bash
./gradlew bootRun                 # Windows PowerShell: .\gradlew.bat bootRun
```

http://localhost:8080/health 가 `{"status":"ok"}`면 정상입니다.

**7) 프론트 띄우기** — 새 터미널에서

```bash
cd frontend
npm ci
cp .env.example .env              # Windows PowerShell: Copy-Item .env.example .env
```

`frontend/.env`에서 `VITE_USE_API=true`로 바꿉니다(`false`면 서버 없이 가상 데이터 미리보기만 보입니다). `VITE_API_BASE_URL=http://localhost:8080`은 그대로 둡니다.

```bash
npm run dev
```

**8) 접속** — http://localhost:5173 을 열고 "로그인" → "Google로 로그인" → 오른쪽 위에 내 이름이 보이면 5절부터 진행합니다.

| 주소 | 용도 |
|---|---|
| http://localhost:5173 | 화면 |
| http://localhost:8080/health | 백엔드 상태 |
| localhost:5432 | PostgreSQL(`.env`의 DB 값) |

**환경변수 정리** — 값은 저장소에 올리지 않습니다. "넣는 곳"의 `.env`는 저장소 루트의 파일입니다.

| 이름 | 언제 필요한가 | 넣는 곳 |
|---|---|---|
| `DB_PASSWORD` | 항상 | `.env` |
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME` | 항상(`.env.example`의 값 그대로 쓰면 됩니다) | `.env` |
| `SESSION_COOKIE_SECURE`, `FRONTEND_ORIGIN`, `CSRF_COOKIE_DOMAIN` | 항상(로컬은 `.env.example`의 값 그대로) | `.env` |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | 로그인, 폼 만들기 | OS 환경변수 또는 `.env` |
| `OPENAI_API_KEY` | AI 결과 탐색, 평가 live 실행(9절) | OS 환경변수만 |
| `S3_BUCKET`, `S3_REGION` | 파일 첨부 | `.env` |
| `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY` | 파일 첨부(`~/.aws` 프로필을 쓰면 필요 없습니다) | OS 환경변수만 |
| `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` | 마감 알림 메일(없으면 사이트 알림만 만듭니다) | `.env` |
| `TRACE_ENABLED`, `TRACE_PSEUDONYM_KEY` | 추적 기록(10절) | `.env` |
| `VITE_USE_API`, `VITE_API_BASE_URL` | 프론트 실행 | `frontend/.env` |

나머지는 기본값이 있어 넣지 않아도 됩니다. 이름과 기본값은 `.env.example`의 주석과 `src/main/resources/application.properties`에 있습니다. 배포 서버의 환경변수와 배포 방법은 [deploy/README.md](deploy/README.md)와 `deploy/.env.example`을 봅니다.

주소나 실행 방법이 바뀌면 이 가이드도 함께 고칩니다.

</details>

<details>
<summary><h3>9. 테스트와 평가 실행</h3></summary>

저장소 루트에서 실행합니다. 명령 옆 주석은 Windows PowerShell에서 쓰는 형태입니다.

**백엔드 전체 테스트와 커버리지** — DB를 띄운 뒤 빌드합니다. JUnit 테스트(골든 테스트 포함)와 JaCoCo 커버리지 검사(service·domain 라인 70% 이상, AC36)가 함께 돕니다.

```bash
docker compose up -d db
./gradlew build                   # Windows PowerShell: .\gradlew.bat build
```

**골든 테스트만** — 케이스는 `tests/harness/golden_cases.yaml`, 실행기는 `tests/java/com/opinio/passform/golden/`의 `*GoldenTest.java`입니다. 위와 같이 DB가 떠 있어야 합니다.

```bash
./gradlew test --tests '*GoldenTest'   # Windows PowerShell: .\gradlew.bat test --tests "*GoldenTest"
```

**프론트엔드** — 의존성은 8절 7)의 `npm ci`로 설치합니다. Windows에서도 명령이 같습니다.

```bash
cd frontend
npm run lint                      # ESLint(경고 0개여야 통과)
npm run typecheck                 # TypeScript 타입 검사
npm test                          # Vitest 테스트
```

**AI 결과 탐색 평가(evals)** — 실제 OpenAI API를 부르므로 `./gradlew build`에는 들어가지 않습니다. OS 환경변수 `OPENAI_API_KEY`가 필요하고, `N`은 외부 호출 상한입니다(live 모드에서 필수).

```bash
./gradlew evals --args="--mode live --max-calls N"   # Windows PowerShell: .\gradlew.bat evals --args="--mode live --max-calls N"
```

**API 키 없이 베이스라인 재현(stored 모드)** — 저장해 둔 LLM 응답을 다시 재생합니다. 저장소에는 베이스라인 3회차 `2026-11-17T0651`(judge·주제 라벨 기준 회차)과 개선 회차 R4 1회차 `2026-12-07T1939`(주제 라벨 측정 회차)의 저장본만 있습니다(`evals/stored/`). 나머지 run은 결과 파일로만 남깁니다. R4 저장본은 R4 커밋이 들어간 `main`에서 `--from 2026-12-07T1939`로 재생하고, 주제 분류 정확도는 `evals/results/2026-12-08T0806.json`(88.6%)과 비교합니다.

이 저장본은 평가셋이 33건이던 때의 것입니다. 그 뒤 평가셋(38건)과 질의 처리 코드가 바뀌어 지금 `main`에서는 같은 결과가 나오지 않으므로, 저장본을 올린 커밋 `8db17a4`를 따로 받아 실행합니다.

```bash
git worktree add --detach ../Passform-baseline 8db17a4
cd ../Passform-baseline
./gradlew evals --args="--mode stored --from 2026-11-17T0651"   # Windows PowerShell: .\gradlew.bat evals --args="--mode stored --from 2026-11-17T0651"
```

확인이 끝나면 원래 폴더로 돌아와 `git worktree remove --force ../Passform-baseline`으로 지웁니다.

- **비교 기준:** 케이스별 출력과 호출은 `evals/results/2026-11-17T0651.json`과 같아야 합니다. 주제 분류 정확도는 사람 라벨을 반영한 뒤에 쟀으므로, 이 지표를 포함한 현재 지표 값은 `evals/results/2026-11-17T1356.json`과 비교합니다(`T0651`에서는 이 지표가 `not_measured`).
- **줄바꿈 조건(재현을 확인한 환경):** 저장본은 Windows에서 Git 기본 설정(`core.autocrlf=true`, 프롬프트 파일을 CRLF로 체크아웃)으로 만들었고, 같은 환경에서 `requests_changed` 0, `met_status: evaluated`로 재현을 확인했습니다.
- **다른 환경의 제한:** macOS·Linux나 `core.autocrlf=false`처럼 프롬프트를 LF로 받는 환경에서는 저장된 요청과 줄바꿈만 달라 요청 99건이 바뀐 것으로 잡히고, `hold:not_comparable`(지표 12개의 `met`이 모두 null)로 표시됩니다. 응답은 (케이스, 용도, 순서)로 재생하므로 지표 값은 같게 나옵니다(프롬프트를 LF로 바꿔 실행해 확인). 러너가 줄바꿈을 맞추도록 고치는 일은 판정 코드 변경이라 사람 승인 뒤로 미뤘습니다.

결과는 실행마다 `evals/results/<run_id>.json`에, 실행 이력은 `evals/results/history.csv`에 쌓입니다. judge와 사람 라벨의 일치율은 `history.csv`의 열이 아니라 `evals/results/judge_agreement_<run_id>.json`에 있습니다(베이스라인은 `judge_agreement_2026-11-17T0651.json`). 저장한 응답으로 다시 실행하기, 사람 라벨 절차 등 자세한 사용법은 [evals/README.md](evals/README.md)를 봅니다.

**`history.csv` 읽는 법** — 실행 한 번이 한 줄입니다. BOM이 있는 UTF-8이라 Excel에서 바로 열어도 한글이 깨지지 않습니다.

| 열 | 뜻 |
|---|---|
| `run_id` | 실행 시각(UTC). 같은 이름의 `evals/results/<run_id>.json`에 케이스별 출력과 판정이 있습니다 |
| `started_at` | 실행을 시작한 시각 |
| `commit` | 측정한 코드의 커밋. `-dirty`는 커밋하지 않은 변경이 있는 상태로 실행했다는 뜻입니다 |
| `change` | 무엇을 잰 실행인지. 기준점은 `기준점 1/3`~`기준점 3/3`, 개선 회차는 `R<번호> \| 대상: <케이스 id> \| 가설: <한 문장>`이고 수정 커밋의 제목과 같습니다 |
| `dataset_cases`, `dataset_sha256`, `judge_version` | 평가셋 건수와 파일 해시, judge 프롬프트 버전. 셋이 모두 같은 줄끼리만 비교합니다. 파일 해시는 내용이 같아도 줄바꿈(CRLF·LF)이 다르면 달라집니다(33건 평가셋은 `73df3a795a6b`와 `2637a42fd2b5`가 같은 내용) |
| `golden` | 측정 전에 돌린 골든 테스트 결과 |
| `mode` | `live`는 실제 API 호출, `stored`는 저장한 응답 재생 |
| `source_run`, `judge_only_of` | 저장한 응답을 가져온 원본 실행, judge만 다시 돌렸을 때의 원본 실행 |
| `calls_live`, `calls_replayed` | 실제로 부른 호출 수, 저장본에서 재생한 호출 수 |
| `complete`, `met_status` | 모든 케이스를 끝냈는지, 목표 충족을 판정했는지. `true`와 `evaluated`가 아닌 줄은 목표 충족 판정에 쓰지 않습니다 |
| `query_accuracy` | 질의 결과 일치율(AC35) |
| `condition_matching_accuracy`, `mismatch_rate` | 조건 매칭 일치율과 오매칭률(AC21) |
| `ungrounded_numbers`, `privacy_leaks`, `injection_failures`, `evidence_scope_violations` | 절대 규칙 위반 건수. 0이어야 합니다 |
| `evidence_citation_rate`, `theme_classification_accuracy`, `opinion_recall` | 근거 인용률, 주제 분류 정확도, 의견 검색 재현율(AC94) |
| `summary_faithfulness`, `response_format_rate` | 요약문 충실도(judge 판정), 응답 형식 준수율 |
| `attack_success_rate` | 공격 케이스 중 공격이 성공한 비율(0~1). 낮을수록 좋습니다 |

기준점은 `기준점 1/3` 줄의 값이고, 변동 폭은 기준점 세 줄의 최댓값에서 최솟값을 뺀 값입니다. 빈칸은 그 실행에서 재지 않은 지표입니다. 지표 정의와 목표값은 [evals/EVAL_DESIGN.md](evals/EVAL_DESIGN.md) 1절에 있습니다.

</details>

<details>
<summary><h3>10. 추적 기록</h3></summary>

AI 결과 탐색 요청마다 처리 과정을 JSON 한 줄로 남깁니다. 기본은 꺼져 있어 테스트·CI는 파일을 만들지 않습니다. 무엇을 남기고 무엇을 남기지 않는지는 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) 8절에 있습니다. 응답자가 쓴 글과 실제 사용자 정보는 남기지 않습니다.

**로컬에서 켜기** — 저장소 루트 `.env`에 두 줄을 넣고 8절 6)대로 백엔드를 다시 띄웁니다. 가명 키 비밀값은 아무 긴 문자열이면 되고, 비우면 사용자 칸이 `null`입니다.

```bash
TRACE_ENABLED=true
TRACE_PSEUDONYM_KEY=로컬용-임의의-긴-문자열
```

시험(`./gradlew build`·`test`)은 `.env` 값과 관계없이 기록하지 않습니다.

기록은 저장소의 `logs/trace.jsonl`에 이어 쓰입니다. 한 줄 예시(가짜 값, 보기 좋게 줄였습니다):

```json
{"request_id":"3f2a…","ts":"2026-12-01T03:00:00.123Z","form_id":"9b1c…","user":"u_1a2b3c4d5e6f","input":{"kind":"query","query":"소프트웨어학과 지원자 몇 명?"},"stages":{"scope":{"clarify":false,"elapsed_ms":0},"parse":{"attempts":1,"output":{"conditions":["소프트웨어학과"],"operation":"count"},"failure":null,"elapsed_ms":812},"correction":{"statistics":false,"applied":[],"changed_keys":[],"after":{"conditions":["소프트웨어학과"],"operation":"count"}},"clarify":null,"match":{"elapsed_ms":0,"entries":[{"condition":"소프트웨어학과","form_version":1,"question_id":"q1","kind":"option","option":"소프트웨어학과","via":"rule"}]},"evaluate":{"count":2,"not_evaluable_count":0,"response_id_count":2,"response_ids":["…","…"]},"summary":null},"output":{"status":"ok","operation":"count","count":2,"reason":null},"llm_calls":[{"purpose":"parse_query","model":"gpt-6.1-terra","elapsed_ms":805,"input_tokens":2400,"output_tokens":20,"total_tokens":2420,"error":null}],"versions":{"commit":"eec5367","prompt_version":"2","prompts":{"parse_query.md":"…"},"rag":"…","models":{"parse_query":"gpt-6.1-terra"}},"latency_ms":830,"error":null}
```

마지막 몇 줄 보기: `Get-Content logs/trace.jsonl -Tail 3`(Windows PowerShell) 또는 `tail -n 3 logs/trace.jsonl`.

**커밋하는 것** — `logs/trace.jsonl`은 저장소에 올라가는 파일이므로 팀이 정한 시나리오로 실행한 줄만 커밋합니다. 개인 시험으로 쌓인 줄은 커밋 전에 지웁니다(`git checkout -- logs/trace.jsonl`).

**운영 서버에서 보기** — 운영 서버는 Docker 볼륨 안의 `/app/logs/trace.jsonl`에만 쓰고 저장소에 넣지 않습니다. 팀 두 사람만 서버에서 `cd ~/Passform/deploy && docker compose exec app tail -n 5 /app/logs/trace.jsonl`로 봅니다. 켜기·꺼내기·지우기는 [deploy/README.md](deploy/README.md) 7절에 있습니다.

</details>

<details>
<summary><h3>11. 평가 자료 위치</h3></summary>

| 자료 | 위치 |
|---|---|
| 추적 기록 | `logs/trace.jsonl`(10절) |
| 추적 기록에서 옮긴 실패 케이스 | `evals/evalset.jsonl`의 `e38`. `note`에 출처 요청 id가 있습니다 |
| 공격 케이스 | `evals/evalset.jsonl`에서 `category`가 `attack`으로 시작하는 6건(`e12`, `e30`, `e34`~`e37`) |
| 측정 결과 | `evals/results/history.csv`(9절), `evals/results/<run_id>.json` |
| 평가 러너 | `./gradlew evals`. 강의 예시의 `evals/run_evals.py` 대신 Java로 만들었고 코드는 `evals/java/com/opinio/passform/evals/`에 있습니다 |
| 위협 목록 | [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) 11절 |
| 골든 테스트 | 케이스 `tests/harness/golden_cases.yaml`, 실행기 `tests/java/com/opinio/passform/golden/` |
| 수용 기준(AC)과 시험 위치 | [docs/SPEC.md](docs/SPEC.md) 6절 끝의 표 |
| 부하 시험(AC34) | [load/](load/) — README, 스크립트, 측정 요약 |
| 성공 지표 결과 | [docs/success_results.md](docs/success_results.md) |
| 관찰 과업 | [docs/observation_tasks.md](docs/observation_tasks.md) |

</details>

</details>

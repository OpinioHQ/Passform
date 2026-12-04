# 위임 기록: 응답 제출 횟수 제한과 요청 크기 한도 (#188, PR #189)

머지 뒤인 2026-12-04에 PR과 작업 대화 기록을 보고 정리했다. 작업 기간은 2026-11-29~12-01이다.

## 구현

- 같은 IP에서 한 폼에 1분 60건, 전체 1분 300건을 넘게 제출하면 429로 거절한다.
- 응답 제출 본문은 100MB, 그 밖의 본문은 2MB까지 받는다. 제작자 첨부 업로드 한도는 그대로다.
- 동시에 받는 업로드 합계는 5GB까지다. CSRF 헤더가 없는 파일 제출은 본문을 받기 전에 403으로 거절한다.
- 단답 1,000자, 장문 20,000자의 기본 글자 수 상한을 둔다.
- 화면은 거절 이유를 안내하고, 파일 합계가 100MB를 넘으면 보내기 전에 막는다.

## 사람이 정한 답

| 질문 | 답 |
|---|---|
| 오류 코드 기대값 표(`ApiExceptionHandlerTest`)를 고칠지 | 새 코드 두 줄만 더하는 변경을 보고 승인(2026-12-01) |
| SPEC·ARCHITECTURE·배포 문서 문구 | 초안 승인(2026-12-01) |
| 1차 리뷰 3~5번 | 고치지 않고 한계와 확인 항목으로 둔다 |

## 회차

| 회차 | 한 일 | 결과 |
|---|---|---|
| 1 | 필터와 한도 구현 | 같은 타입의 CORS 설정이 두 개라 서버가 뜨지 않음. 이름을 지정해 해결. 시험 4건은 CSRF 토큰 방식 문제로 실패해 쿠키와 헤더를 함께 보내게 고침 |
| 2 | 전체 build | 1068건 중 `ExportApiTest` 1건 실패. 단독으로는 통과. PC 절전 중 DB 연결 대기로 추정 |
| 3 | 결함 주입 | 첫 실행은 스크립트 문제로 무효. 다시 돌려 백엔드 13회차, 화면 4회차 모두 잡힘 |
| 4 | 별도 에이전트 검토 | 긴 폼 ID가 기록 키로 쌓여 메모리를 쓰는 문제 1건. 길이가 고정된 해시 키로 바꾸고 시험을 더함 |
| 5 | 새 main 위로 옮김 | 기존 실제 서버 시험 8건 실패. 새 시험이 함께 쓰는 서버 설정의 CSRF 저장소를 바꾼 것이 원인. 시험 설정을 나누자 이번에는 DB 연결 수를 넘김. 새 시험들이 설정 하나(`GuardContextTest`)를 함께 쓰게 해 해결 |
| 6 | 최종 확인 | `./gradlew build` 1,100건 통과. 화면은 시간 제한 30초에서 650건 중 1건 실패(`MyForms.live`, main에서도 실패) |
| 7 | 1차 리뷰 반영(`495c865`, `8a0c698`, `3db941e`) | 배포 설정에 환경변수 5개, 처리방침에 접속 IP 사용을 더함 |

## 지시와 다르게 했거나 AI가 정한 것

| 내용 | 이유나 결과 |
|---|---|
| CSRF 헤더 없는 파일 제출의 403은 본문 없이 상태 코드만 보냄 | 기존 CSRF 거절도 본문이 없어 같은 모양으로 맞춤 |
| 답 JSON 2MB 검사는 필터 다음 단계에서 함 | 파일 제출을 나눈 뒤에야 크기를 알 수 있고, 필터에서 나누면 로그인 확인 전에 본문을 받게 됨 |
| 다른 경로에서 길이를 밝히지 않은 파일 전송도 413 | Tomcat이 본문을 직접 읽어 앱이 2MB에서 끊을 수 없음. 제작자 첨부는 제외 |
| `server.tomcat.max-swallow-size`를 -1에서 2MB로 바꿈 | 거절한 요청을 끝까지 받지 않게 함 |
| 빌더에 이미 저장된 큰 글자 수는 그대로 보임 | 새로 넣는 값만 막음. 판정은 기본 상한으로 함 |

## 결함 주입

백엔드는 프롬프트에 적은 13가지를 하나씩 넣었다. 횟수 세는 기준 5가지, 본문 크기와 업로드 합계 4가지, 필터 응답의 CORS 헤더 1가지, 글자 수 상한 3가지다. 목록은 아래 원본 프롬프트의 "결함 주입 확인"에 있다. 화면은 4회차를 넣었다. 17회차 모두 해당 시험이 실패했고, 회차마다 시험이 실제로 돌았는지 결과 파일과 실행 출력으로 확인했다.

## 측정 (로컬)

| 요청 | 결과 |
|---|---|
| CSRF 헤더 없는 150MB 파일 제출, 적용 전 | 끝까지 받고 임시 폴더에 약 145MB가 쌓임 |
| 같은 요청, 적용 후 | 0.5초 안에 403, 임시 폴더 0 |
| 150MB 제출(길이를 밝히지 않은 전송 포함) | 다 받기 전에 413 |
| Caddy를 거친 JSON 2.1MB | 413과 CORS 헤더 |
| Caddy를 거친 제작자 첨부 200MB | 앱까지 도달 |

Windows의 Docker 포트 전달을 거치면 거절 응답이 멈추는 현상이 있었다. Docker 네트워크 안에서는 정상이었다.

## 리뷰

| 리뷰 | 결과 | 반영 |
|---|---|---|
| 1차 | 변경 요청 | 회차 7 |
| 2차 | 승인 | 없음 |

## 사람 화면 확인

로컬의 실제 화면에서 아래 네 가지를 확인 완료함.

| 확인한 것 | 결과 |
|---|---|
| 빌더의 장문 "최대 글자 수"에 30000 입력 | 20,000을 넘는 값은 들어가지 않음 |
| 제한 없는 장문에 20,001자 입력 | "최대 20,000자까지 입력할 수 있어요." 안내가 보임 |
| 합계 100MB를 넘는 파일을 붙여 제출 | 한 번에 보내는 파일은 모두 합쳐 100MB까지라는 안내가 보임 |
| 1분 안에 같은 폼에 61번째 제출 | "제출이 잠시 몰렸어요. 1분 뒤 다시 제출해 주세요." 안내가 보이고 쓴 답이 남음. 1분 뒤에는 제출됨 |

## 알려진 한계

- 남용을 모두 막지는 못한다. 선착순 폼을 채워 마감시키거나 제작자의 저장 용량을 쓰는 것은 새 한도 안에서도 가능하다(PR 본문과 ARCHITECTURE 10절에 적음).
- 답 JSON이 2MB를 넘으면 거절된다. 장문 문항 30개 이상이 모두 꽉 찬 폼에서 생길 수 있다.
- 횟수는 서버 메모리에 센다. 서버 한 대를 전제로 한다.

## 수용 판단

- **판정:** 수용.
- **근거:** 관련 문제를 다루는 로컬 시험이 통과하고, 기존 서비스 기능에도 문제가 없는 것을 확인하고 최종 채택했다.

## 원본 프롬프트

공개하지 않는 로컬 파일을 가리키는 두 줄("범위 밖" 목록과 참조 표에서 한 줄씩)은 뺐다. 나머지는 실제로 전달한 그대로다.

`````text
### [구현 내용]

`main`에서 `fix/submission-abuse-limits` 브랜치를 만든다. 셸은 PowerShell 또는 Git Bash.

보안 감사의 H-1(비로그인 제출 남용)과 H-2(요청 크기 한도 과대)를 줄인다. 다섯 가지를 한 PR로 한다.

- 응답 제출 횟수 제한
- 요청 크기 한도
- 동시 업로드 상한
- CSRF 헤더 없는 multipart 사전 거부
- 단답·장문 기본 글자 수 상한

### [목표]

- 대량 자동 제출을 늦춘다. 같은 IP·같은 폼은 1분 60건, 같은 IP 전체는 1분 300건을 넘으면 429로 거부된다. 한 반 40명이 같은 IP로 같은 폼에 동시에 제출하는 정상 사용은 통과한다.
- 로그인 없이 보낸 큰 요청이 서버 디스크·메모리를 차지하기 전에 끊긴다.
  - 응답 제출·수정은 100MB, 그 밖의 요청은 2MB가 한도다.
  - 서버 전체가 동시에 받는 응답 업로드는 5GB까지다.
  - CSRF 헤더 없는 multipart는 본문을 받기 전에 거부된다.
- 제작자가 글자 수를 정하지 않은 단답·장문에도 서버 기본 상한이 걸린다.
- 정상 제출, 문항별 25MB, 제작자 500MB, 제작자 첨부 업로드, 초안 보존 동작은 바뀌지 않는다.
- **H-1은 "부분 완화"다.** 선착순 강제 마감(30명 폼은 1분 30건이면 찬다)과 제작자 500MB 소진(100MB 요청 5건이면 찬다)은 새 한도 안에서도 가능하다. 이 남는 위험을 이슈 본문과 PR 본문에 적고, "H-1 해결"로 보고하지 않는다.

### [절대 규칙]

**AGENTS.md 3~5절을 따른다.**

**0. 필터 구조 (모든 항목에 공통)**

| 항목 | 규칙 |
|---|---|
| 위치 | 횟수·크기·동시 업로드·CSRF 헤더 검사는 Spring Security 체인 **밖**의 서블릿 필터로 만든다. 새 `@Configuration` 클래스에서 `FilterRegistrationBean`으로 Spring Security보다 앞 순서에 등록한다. `@Component`를 붙이지 않고 `SecurityConfig`에 두지 않는다 |
| 본문 | 판정 전에 요청 본문과 요청 파라미터를 읽지 않는다. 읽으면 Tomcat이 multipart 본문 전체를 디스크에 받기 때문이다 |
| 상태·본문 | 필터는 `DomainException`을 만들어 `HandlerExceptionResolver`로 advice에 넘긴다. HTTP 상태와 `{error: "코드"}` 본문은 advice가 정한다(AGENTS.md 5절) |
| CORS | 필터가 거부한 응답(429·413·503·403)에도 `CorsConfigurationSource` 빈의 설정으로 `Access-Control-Allow-Origin`·`Access-Control-Allow-Credentials`를 붙인다. 붙이지 않으면 화면(`app.passform.kr`)이 응답을 읽지 못해 정한 문구 대신 일반 오류가 보인다 |
| 시험 격리 | 새 시험이 남긴 횟수·동시 업로드 기록이 다른 시험 클래스로 새지 않게 한다. `DatabaseTest`는 문맥 하나를 공유하고 실제 서버(RANDOM_PORT)를 띄운다 |

**1. 응답 제출 횟수 제한 (사람이 정함)**

| 항목 | 규칙 |
|---|---|
| 대상 | `POST /forms/{form_id}/responses`(JSON·multipart 모두). 로그인·비로그인 제출 모두 |
| 상한 | 같은 IP·같은 `form_id`는 1분 60건, 같은 IP 전체(모든 폼 합계)는 1분 300건. 둘 중 하나라도 넘으면 거부한다 |
| `form_id` | 경로의 값을 문자열 그대로 쓴다. DB를 조회하지 않는다 |
| 세는 요청 | `X-XSRF-TOKEN` 헤더가 있는 요청만 센다. 다른 사이트의 브라우저는 이 헤더를 붙일 수 없으므로, 악성 페이지가 방문자 브라우저로 요청을 보내 남의 IP를 막을 수 없다. 헤더가 있는 요청은 판정 결과(201·400·403·409·413)와 관계없이 센다. 429로 거부한 요청은 세지 않는다 |
| 응답 | `429 {error: "too_many_requests"}`와 `Retry-After` 헤더(초). 응답·파일·저장 사용량을 바꾸지 않는다 |
| 시간 창 | 고정 1분 창. 칸마다 (창 시작 시각, 건수)만 저장한다. 주입한 `Clock`으로만 잰다(AGENTS.md 5절). 시험은 앞으로 돌릴 수 있는 시험용 시계로 1분 경과를 판정한다 |
| IP | `request.getRemoteAddr()`만 쓴다. `X-Forwarded-For`를 직접 읽거나 해석하지 않는다. Caddy 뒤의 실제 IP는 `server.forward-headers-strategy=native` 설정에 맡기고, 위조 방지는 Caddy가 받은 `X-Forwarded-For`를 버리는 기본 동작에 맡긴다. Caddyfile에 `trusted_proxies`를 두지 않는다 |
| IPv6 | 앞 64비트로 묶어 한 IP로 센다 |
| 메모리 | 서버 메모리에 둔다. 칸 수 상한은 100,000(설정값)이다. 창이 지난 칸은 지운다. 아직 창이 안 지난 칸만으로 상한이 찼으면, 기록이 없는 새 칸의 요청은 기록하지 않고 통과시킨다 |
| 의존성 | 새 의존성(Bucket4j 등)과 Caddy 플러그인을 쓰지 않는다. 서버가 한 대라는 전제다(ARCHITECTURE 10절) |
| 설정 | 60·300·1분·100,000은 `application.properties`의 설정값으로 두고 환경변수로 바꿀 수 있게 한다 |
| 화면 | 429면 "제출이 잠시 몰렸어요. 1분 뒤 다시 제출해 주세요."를 보인다. 쓴 답과 브라우저 초안·계정 초안을 그대로 둔다(SPEC 224행) |

- 제출 총횟수는 계속 제한하지 않는다(AC51의 원래 뜻을 유지).

**2. 요청 크기 한도 (사람이 정함)**

한도는 Content-Type이 아니라 **경로**로 나눈다. Content-Type을 바꿔 한도를 피할 수 없게 하기 위해서다.

| 대상 | 한도 | 넘으면 |
|---|---|---|
| 응답 제출·수정 multipart(`POST /forms/{form_id}/responses`, `PATCH /me/responses/{response_id}`)의 요청 전체 | 100,000,000바이트 | `413 {error: "file_too_large"}` |
| 위 multipart의 `data` 부분(답 JSON) | 2,000,000바이트 | `413 {error: "request_too_large"}`(새 오류 코드) |
| 제작자 첨부 업로드(`POST /forms/{form_id}/attachments`, `POST /forms/{form_id}/questions/{question_id}/attachments`) | 바꾸지 않는다(SPEC 177행) | — |
| 그 밖의 모든 경로, 모든 Content-Type의 요청 본문 | 2,000,000바이트 | `413 {error: "request_too_large"}` |

- 서버 쪽 판정
  - `Content-Length`가 한도를 넘으면 본문을 읽기 전에 거부한다.
  - 응답 제출·수정 경로에 `Content-Length` 없는 multipart가 오면 본문을 읽기 전에 `413 file_too_large`로 거부한다. 브라우저의 FormData 전송에는 항상 `Content-Length`가 있다.
  - multipart가 아닌 본문은 한도를 넘는 순간 읽기를 끊는다. 읽는 중에 끊긴 JSON도 `400 invalid_request`가 아니라 `413 request_too_large`로 낸다.
  - `data` 부분 2MB 판정을 구현할 수 없으면 멈추고 묻는다.
- Caddy 쪽 판정
  - 경로별 `request_body max_size`로 `Content-Length` 없는(chunked) 요청도 끊는다.
  - 경로별 한도는 서로 겹치지 않는 매처(`handle` 블록 등)로 나눈다. 기본 2MB와 제작자 첨부 경로가 겹치면 제작자 첨부가 2MB로 막힌다.
  - Caddy가 끊을 때도 앱과 같은 JSON 오류 본문과, 0번 표의 CORS 헤더 두 개(`https://app.passform.kr` 출처)를 준다.
- 한도를 넘은 요청을 끝까지 받지 않는다. `server.tomcat.max-swallow-size=-1`을 어떻게 바꿀지는 이 규칙에 맞춰 정하고 보고한다.
- 문항별 25MB 판정(`413 file_too_large`)과 제작자 500MB 판정(`409 storage_quota_exceeded`)은 그대로 둔다.
- 화면
  - 제출 전에 보낼 파일 합계가 100,000,000바이트를 넘으면 보내지 않고 `file_too_large` 문구를 보인다(문항별 25MB 사전 검사와 같은 방식). 서버가 일찍 끊으면 브라우저가 413 본문을 못 받을 수 있기 때문이다.
  - `file_too_large` 문구: "한 문항의 파일 합계는 25MB까지, 한 번에 보내는 파일은 모두 합쳐 100MB까지예요."(기존 시험이 "25MB까지"를 검사하므로 이 글자를 지킨다)
  - `request_too_large` 문구: "보내는 내용이 너무 커요. 내용을 줄여 다시 시도해 주세요."
  - 두 경우 모두 쓴 답과 초안을 그대로 둔다. 계정 초안 자동 저장이 413을 받으면 기존 자동 저장 실패 표시를 쓴다.

**3. 동시 업로드 상한 (사람이 정함)**

| 항목 | 규칙 |
|---|---|
| 대상 | 응답 제출·수정 multipart(2번 표의 첫 줄과 같은 경로) |
| 상한 | 서버 전체에서 지금 받는 중인 요청들의 `Content-Length` 합계가 5,000,000,000바이트(설정값)를 넘게 되는 새 요청은, 본문을 읽기 전에 `503 {error: "storage_unavailable"}`(기존 오류 코드)로 거부한다 |
| 해제 | 요청이 성공·실패·중단 어느 쪽으로 끝나도 합계에서 뺀다 |
| 화면 | `storage_unavailable`은 기존 처리가 있으면 그대로 쓰고, 없으면 "지금은 파일을 받을 수 없어요. 잠시 후 다시 제출해 주세요."를 보인다. 쓴 답과 초안을 그대로 둔다 |

- 운영 디스크(EBS)는 30GB이고 OS·docker 이미지·DB·백업·로그와 함께 쓴다(사람이 알려 준 값).

**4. CSRF 헤더 없는 multipart 사전 거부 (사람이 정함)**

| 항목 | 규칙 |
|---|---|
| 대상 | 모든 경로의 multipart 요청(`Content-Type: multipart/*`) |
| 판정 | `X-XSRF-TOKEN` 헤더가 없으면 본문을 읽기 전에 403으로 거부한다. 응답 모양은 지금 CSRF 거부와 같게 한다(상태 403, 본문 없음). CORS 헤더는 0번 표대로 붙인다 |
| 바꾸지 않는 것 | Spring Security의 CSRF 설정(`SecurityConfig.java` 33행)은 그대로 둔다. 화면은 이미 항상 헤더로 보낸다(`client.ts` 62~66행) |
| 이유 | 헤더가 없으면 Spring Security가 요청 파라미터에서 토큰을 찾고, 그때 Tomcat이 multipart 본문 전체(최대 501MB)를 디스크에 받는다 |

- 기존 DB 시험은 MockMvc에 Spring Security 필터만 붙여(`webAppContextSetup` + `springSecurity()`) 새 필터를 거치지 않는다. 그러므로 새 필터는 실제 서버 시험으로 확인한다.
- 실제 서버로 도는 기존 시험(`CsrfRealServerTest`, `MultipartRealServerTest` 등)이 새 필터 때문에 깨지면 고치지 말고 멈추고 묻는다.

**5. 단답·장문 기본 글자 수 상한 (사람이 정함)**

| 항목 | 규칙 |
|---|---|
| 기본 상한 | 단답(`short_answer`) 1,000자, 장문(`long_answer`) 20,000자. 글자 세는 기준은 AC53과 같다(공백·줄바꿈 포함, 화면과 서버 같은 기준) |
| 제출 | "제작자 값(`character_limit`)과 기본 상한 중 작은 값"으로 판정한다. 넘으면 `400 character_limit_exceeded`와 `question_ids` |
| 제출 후 수정 | 같은 기준으로 판정한다. 다만 답이 저장된 답과 글자까지 같으면 기본 상한 검사를 하지 않는다. 기본 상한을 넣기 전에 긴 답을 제출한 응답자가 다른 문항을 고칠 수 있게 하기 위해서다. 제작자가 정한 `character_limit` 검사는 지금처럼 모든 답에 한다 |
| 초안 | 계정 초안과 브라우저 초안은 상한을 넘어도 저장한다(AC53). 계정 초안의 크기는 2MB 한도만 받는다 |
| 스키마 | `form.schema.json`은 바꾸지 않는다. 저장된 `character_limit` 값도 바꾸지 않는다 |
| 빌더 | 최대 글자 수 입력 칸의 최댓값을 유형별 기본 상한으로 둔다. 기본·빠른 모드 모두 같은 문항 편집기(`QuestionEditor`)를 쓴다 |
| 응답 화면 | 상한 표시·판정·안내 문구를 모두 "제작자 값과 기본 상한 중 작은 값"을 계산하는 함수 하나로 만들고, 서버와 같은 상수를 쓴다. 제작자 값이 없는 문항에는 `현재/상한` 표시를 새로 띄우지 않고, 기본 상한을 넘으면 "다음"·제출 때 문항 아래에 "최대 20,000자까지 입력할 수 있어요."(단답은 1,000자)로 알린다. 제출 후 수정 화면에서는 저장된 답과 같은 답을 기본 상한으로 막지 않는다 |
| 기존 폼 | 저장된 제작자 값이 기본 상한보다 큰 폼은 판정·표시만 기본 상한으로 한다. 빌더에서 그런 문항을 열었을 때의 처리는 정하지 않았다. 필요하면 멈추고 묻는다 |

**6. 측정 (로컬 실제 서버에서, 결과만 보고)**

- 4번을 넣기 전과 뒤에, 헤더 없는 큰 multipart를 다음 두 곳에 보내 본다. 서버가 거부하기 전에 본문을 디스크에 받는지 잰다.
  - 제작자 첨부 경로
  - 존재하지 않는 임의 POST 경로

**7. 문서 (에이전트 초안 → 사람 승인)**

- 고칠 곳:
  - SPEC 48행(제출 횟수)과 AC51(488·489행): 1분 상한 예외(IP·폼 60건, IP 전체 300건, CSRF 헤더 있는 요청만 셈)
  - SPEC 173행과 AC53(401·402행): 기본 상한, 수정 때 바뀌지 않은 답 예외
  - SPEC 196·202행 오류 목록: `429 too_many_requests`, `413 request_too_large`, `503 storage_unavailable`(동시 업로드)
  - SPEC 229행과 AC64(467·468행): 요청 전체 100MB
  - SPEC 5절 첫머리(96행 근처): 경로별 2MB 공통 규칙, multipart에는 CSRF 헤더가 필요하다는 규칙
  - ARCHITECTURE 10절: Caddy 경로별 한도, 서버 메모리 횟수 제한과 서버 한 대 전제, 동시 업로드 5GB와 EBS 30GB
  - `deploy/README.md` 7절: 앱과 Caddy 재시작 절차
- 새 AC는 만들지 않는다. 시험 이름이 바뀌거나 늘면 SPEC의 추적 표(612행 이후)도 맞춘다.
- 문구는 커밋 전에 보고에 원문으로 적고, 사람 승인 뒤에 커밋한다. 파일의 줄바꿈 형식은 바꾸지 않는다.

**시험·판정 기준 파일 변경 (허락한 범위)**

- `ErrorCode`에 `TOO_MANY_REQUESTS`(429)와 `REQUEST_TOO_LARGE`(413)를 더한다. `ErrorCode.java` 6행 주석대로 `ApiExceptionHandlerTest`의 EXPECTED 표에 **이 두 줄만** 더한다. 다른 줄과 단언문은 바꾸지 않는다.
- 이 변경의 diff를 보고에 적는다. 사람이 diff를 보고 승인한 뒤에 커밋한다.
- 이 밖에 AGENTS.md 4절에 나열된 시험·판정 기준 파일은 바꾸지 않는다. 기존 시험이 깨지면 고치지 말고 멈추고 묻는다.

**하지 않는 것**

- 선착순 폼 대책(로그인 필수, 봇 확인)
- 폼별·IP별 응답 용량 상한
- 분석·내보내기 API의 횟수 제한(ARCHITECTURE 75행 결정)
- 제작자 첨부 업로드 한도 변경
- Spring Security CSRF 설정 변경
- 사용 경험 평가 API 변경
- 새 의존성 추가
- 운영 서버(`api.passform.kr`)로 시험 요청 보내기

**결함 주입 확인**

- 새 시험마다, 구현을 잠시 되돌리면 그 시험이 실패하는지 본다.
- 바꿔 볼 것:
  - CSRF 헤더 없는 요청도 횟수에 세기
  - 429로 거부한 요청도 세기
  - `X-Forwarded-For`를 직접 읽기
  - IP 전체 300건 판정 빼기
  - 칸 수 상한을 넘겨도 계속 쌓기
  - 크기 판정을 Content-Type 기준으로 바꾸기
  - 100MB 판정을 파일을 다 받은 뒤로 옮기기
  - 동시 업로드 합계에서 끝난 요청을 빼지 않기
  - 헤더 없는 multipart를 통과시키기
  - 필터 응답에서 CORS 헤더 빼기
  - 기본 상한 대신 제작자 값만 보기
  - 수정 때 바뀌지 않은 답도 기본 상한으로 막기
  - 초안 저장에도 글자 수 상한 걸기
- 테스트 결과(백엔드 XML, 프론트 실행 출력)로 그 회차가 실제로 돌았는지 확인한다. 실행 기록이 없는 회차는 무효로 보고 다시 돌린다.

**멈추고 물을 때**

- 같은 실패로 3회차를 넘길 때
- 2시간을 넘길 때
- 허락한 범위 밖의 시험·판정 기준 파일을 바꿔야만 통과할 때
- 위 규칙과 SPEC에 없는 판단이 필요할 때

질문은 맥락을 적은 객관식으로 한다.

### [참조]

행 번호는 main `eec5367` 기준이다. 어긋나면 내용으로 찾는다.

| 무엇 | 위치 |
|---|---|
| 제출 횟수 | `docs/SPEC.md` 48행, AC51(488·489행) |
| 글자 수 | `docs/SPEC.md` 173행, AC53(401·402행) |
| 수정 때 제출 버전으로 검증 | `docs/SPEC.md` 217행 |
| 제출·수정 API 오류 목록 | `docs/SPEC.md` 196·202행 |
| 5절 공통 규칙 | `docs/SPEC.md` 94~98행 |
| 파일 한도·용량 | `docs/SPEC.md` 177·179·229행, AC64(467·468행), AC65(469·470행) |
| 실패 시 초안 보존 | `docs/SPEC.md` 224행 |
| 배포 구조·LLM 횟수 결정 | `docs/ARCHITECTURE.md` 75행, 10절(113행~, 164행) |
| 배포 설정 | `deploy/Caddyfile`, `deploy/compose.yml` 68~71행, `deploy/README.md` 7절 |
| 서버 설정 | `src/main/resources/application.properties` 34~41행 |
| 보안 설정 | `config/SecurityConfig.java` 31(CORS)·33(CSRF)·37·39(공개 경로)행 |
| 제출·수정 controller | `controller/SubmissionController.java` 54행, `controller/ResponseFileController.java` 62·73·95행 |
| 본문을 문자열로 받는 API | `controller/AnalysisController.java` 27행, `controller/ExportController.java` 32행 |
| 파일 검사 | `service/ResponseFileService.java` 76~89행, `service/ResponseFileLimits.java` |
| 수정 검증 | `service/ResponseChangeService.java` 111~119행 |
| 글자 수 판정 | `domain/form/AnswerValidator.java` 55행 |
| 오류 코드·매핑 | `domain/error/ErrorCode.java` 6행, `controller/advice/ApiExceptionHandler.java` 57~65행 |
| 화면 API 호출 | `frontend/src/api/client.ts` 47(주소)·52·62~66(CSRF 헤더)·84행 |
| 화면 오류 처리 | `frontend/src/pages/ResponsePage.tsx` 530~560행, `frontend/src/response/changeErrors.ts` 7행 |
| 화면 파일 사전 검사 | `frontend/src/response/ResponseFilePicker.tsx` 6행, `frontend/src/pages/ResponsePage.tsx` 320행 |
| 화면 글자 수 | `frontend/src/response/answerCheck.ts` 73·121행, `frontend/src/pages/ResponsePage.tsx` 688행, `frontend/src/builder/QuestionEditor.tsx` 254행 |
| 기존 시험 | `src/test/` 아래 `SecurityConfigTest`(124행: 401 응답의 CORS 헤더), `SecurityDefaultsTest`, `CsrfRealServerTest`, `MultipartRealServerTest`(실제 Tomcat multipart 시험의 본보기), `support/DatabaseTest`, `SubmissionControllerTest`, `SubmissionServiceTest`, `ResponseFileApiTest`, `ResponseLimitConcurrencyTest`(같은 IP로 90건 제출), `AnswerValidatorTest`, `ApiExceptionHandlerTest`(85~88행), `frontend/src/response/ResponseFiles.test.tsx`(162행) |
| 완료의 정의 | AGENTS.md 6절 |

### [완료 기준]

1. 백엔드 시험이 통과한다. 새 필터의 시험은 실제 서버(`MultipartRealServerTest` 방식)나 새 필터를 명시적으로 붙인 MockMvc로 한다.
   - 횟수 제한
     - 같은 IP·같은 폼의 61번째 제출은 429와 `Retry-After`를 받고, 응답·파일·사용량이 바뀌지 않는다.
     - 같은 IP가 서로 다른 폼 6개에 50건씩 보내면 301번째부터 429다.
     - 다른 IP는 통과한다. 시험용 시계를 1분 앞으로 돌리면 같은 IP도 다시 통과한다.
     - `X-XSRF-TOKEN` 헤더 없는 요청은 몇 건이 와도 세지 않는다. 429로 거부한 요청도 세지 않는다.
     - 로그인 제출도 센다.
     - IPv6 같은 /64의 서로 다른 주소는 한 IP로 센다.
     - 칸 수 상한이 찬 동안 새 칸의 요청은 기록 없이 통과하고, 칸 수가 상한을 넘지 않는다.
     - `server.forward-headers-strategy=native`인 실제 서버에서 `X-Forwarded-For: 203.0.113.1`과 `203.0.113.2`는 서로 다른 IP로 센다(Caddy 뒤 동작의 재현). 코드는 `getRemoteAddr()`만 쓴다.
   - 요청 크기
     - 100,000,000바이트를 넘는 multipart 제출·수정은 413 `file_too_large`이고 응답·파일·사용량이 바뀌지 않는다.
     - 응답 제출 경로에 `Content-Length` 없는(chunked) multipart를 보내면 본문을 읽기 전에 413 `file_too_large`다.
     - 서로 다른 두 문항에 각 25MB(AC64)는 계속 통과한다.
     - 2,000,001바이트 본문은 공개 제출(JSON), `PATCH /forms/{form_id}`, 초안 저장, `POST /forms/{form_id}/analyze`(`text/plain`으로 보낸 경우 포함)에서 각각 413 `request_too_large`다. chunked로 보낸 경우도 같다. 2,000,000바이트 이하는 크기 때문에 거부되지 않는다.
     - multipart 제출의 `data` 부분이 2,000,001바이트면 413 `request_too_large`다.
   - 동시 업로드: 받는 중인 합계가 5GB를 넘게 되는 요청은 503 `storage_unavailable`이다. 앞선 요청이 끝나면 다시 받는다. 시험은 설정값을 작게 바꿔 한다.
   - CSRF 헤더: 헤더 없는 multipart는 경로와 관계없이 403이고, 임시 폴더에 파일이 생기지 않는다.
   - CORS: 허용 출처에서 온 429·413·503·403 응답에 `Access-Control-Allow-Origin`과 `Access-Control-Allow-Credentials`가 있다.
   - 글자 수
     - 제작자 값이 없는 단답은 1,000자 통과, 1,001자 400이다. 장문은 20,000자 통과, 20,001자 400이다.
     - 제작자 값이 30,000인 장문도 20,001자는 400이다. 제작자 값이 50이면 51자는 400이다(기존 동작).
     - 25,000자 장문이 저장된 제출 응답에서 그 답은 그대로 두고 다른 문항만 고친 수정은 통과한다. 그 장문을 25,001자로 고치면 400이다.
     - 20,001자 답이 든 계정 초안은 저장된다.
   - 제작자 첨부 업로드의 기존 시험이 그대로 통과한다. `ResponseLimitConcurrencyTest`를 포함한 기존 시험이 모두 통과한다.
2. 프론트 시험이 통과한다.
   - 429·413(`file_too_large`, `request_too_large`)·503(`storage_unavailable`) 응답에 정한 문구가 보이고 쓴 답이 남는다.
   - 파일 합계가 100,000,000바이트를 넘으면 요청을 보내지 않고 `file_too_large` 문구가 보인다.
   - 빌더의 최대 글자 수 칸이 유형별 기본 상한을 넘는 값을 받지 않는다.
   - 제작자 값이 없는 장문에 20,001자를 넣으면 문항 아래에 안내가 보이고, `현재/상한` 표시는 새로 생기지 않는다. 제작자 값이 30,000인 장문은 상한이 20,000으로 보인다.
   - 제출 후 수정 화면에서 저장된 25,000자 답을 그대로 두면 막히지 않는다.
   - 기존 시험이 모두 통과한다. `ResponseFiles.test.tsx`는 바꾸지 않았다.
3. 로컬 실제 서버(Tomcat으로 띄운 서버)에서 잰 결과를 보고에 적는다.
   - 150MB multipart 제출과 150MB chunked 제출이 다 받기 전에 끊기는지
   - 임시 폴더에 파일이 남지 않는지
   - 절대 규칙 6번의 측정(4번 적용 전·후)
4. 로컬에서 Caddy 컨테이너를 로컬 앱 앞에 띄워 확인한다. `caddy validate`도 통과한다.
   - JSON 2.1MB → 413 JSON 본문과 CORS 헤더
   - 응답 제출 150MB → 413
   - 응답 제출 150MB chunked → 413
   - 제작자 첨부 200MB → 앱까지 도달
5. `./gradlew build`, `frontend`의 `npm run lint`·`npm run typecheck`·`npm test`가 통과한다.
6. 결함 주입으로 새 시험이 실패하는 것을 확인했다.
7. 사람이 확인할 절차를 보고에 적는다. 한 번에 따라 할 수 있게 어디를 누르고 무엇이 보여야 하는지까지 적는다. 서버 재배포는 사람이 머지 뒤에 한다.
   - 로컬 응답 화면에서 같은 폼을 61번 제출하는 방법(브라우저 개발자 도구 콘솔용 짧은 스크립트 포함)과, 61번째에 보여야 할 문구
   - 파일 문항 폼에 합계 100MB를 넘는 파일을 골라 제출했을 때의 문구
   - 빌더에서 장문 최대 글자 수에 30000을 넣었을 때 보여야 할 것
   - 제한 없는 장문에 20,001자를 넣고 "다음"·제출을 눌렀을 때의 안내
   - 머지·재배포 뒤 운영 확인: 서로 다른 두 망(예: 집 와이파이와 휴대폰 데이터)에서 같은 폼에 제출해 둘 다 통과하는지. 모든 요청이 Caddy IP 하나로 세지면 서비스 전체가 1분 300건으로 막히므로 꼭 확인한다.

### [깃허브 규칙]

- 커밋·이슈·PR·브랜치 형식은 README.md의 Github 절을 따른다.
- 이슈는 새로 만든다. 이슈 본문을 먼저 보고에 적고, 사람 승인 뒤에 만든다.
  - 이슈 본문에 "H-1 부분 완화"와 남는 위험(선착순 강제 마감, 제작자 500MB 소진)을 적는다.
  - 1순위 골든을 둘지는 이슈 초안에 제안만 하고 사람이 정한다.
- 사람 승인 뒤에만 커밋·push·PR을 한다. PR 제목은 `[fix] 응답 제출 횟수 제한과 요청 크기 한도 (#이슈번호)`, 본문은 README.md를 따른다.
- PR 본문에 `ApiExceptionHandlerTest`를 바꾼 내용(두 줄 추가)과 사람 승인 근거를 적는다.
- 리뷰어는 `gh pr create --reviewer ye-nni`로 지정한다.

### [보고]

- 보고 순서: 실행한 명령과 결과 / 완료 기준 항목별 결과 / 추가한 의존성과 이유 / 지시와 다르게 한 것 / 판단이 필요해 멈춘 것 / PR 링크와 CI 결과.
- 완료 기준 항목별 결과: 결과 전체를 다 보고하지 않고, 실패하거나 특이사항이 있는 결과만 보고한다.
- 함께 적을 것:
  - 이슈 본문
  - 더할 SPEC·ARCHITECTURE·`deploy/README.md` 문구의 원문
  - `ApiExceptionHandlerTest` 변경의 diff
  - `max-swallow-size`를 어떻게 바꿨고 왜 그렇게 했는지
  - 로컬 실제 서버와 로컬 Caddy 측정 결과
  - 사람 확인 절차
- 머지 뒤 서버 재배포가 필요하다는 것(앱과 Caddy 둘 다)과 그 명령을 적는다.
`````

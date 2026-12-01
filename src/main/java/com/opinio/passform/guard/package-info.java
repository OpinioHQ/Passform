/**
 * 요청 앞단의 남용 방지(보안 감사 H-1·H-2). Spring Security 체인보다 앞에서 도는 서블릿 필터다.
 * 판정 전에 요청 본문과 요청 파라미터를 읽지 않는다. 읽으면 Tomcat이 multipart 본문 전체를 디스크에 받는다.
 * 거부할 때는 {@code DomainException}을 advice로 넘겨 상태와 본문을 advice가 정하게 하고, CORS 헤더를 직접 붙인다.
 * 필터는 {@code config.RequestGuardConfig}에서만 등록한다. {@code @Component}를 붙이지 않는다.
 */
package com.opinio.passform.guard;

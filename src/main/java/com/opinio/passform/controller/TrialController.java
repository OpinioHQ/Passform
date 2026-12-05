package com.opinio.passform.controller;

import java.time.Duration;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.opinio.passform.service.CurrentUserService;
import com.opinio.passform.service.TrialService;
import com.opinio.passform.service.TrialService.TrialStarted;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

// 공모전 기간 한정 로그인 없는 체험(SPEC 4절, AC96). 두 경로 모두 로그인 없이 부른다. 시작은 CSRF 토큰이 있어야 한다.
@RestController
public class TrialController {

	private final TrialService trials;

	private final CurrentUserService currentUser;

	private final SecurityContextRepository contexts = new HttpSessionSecurityContextRepository();

	// 체험 세션의 유휴 시간(사람 결정 12/5). 체험 데이터를 지우는 24시간과 맞춘다. Google 로그인 세션과 전역 설정은 그대로다.
	private final Duration sessionTimeout;

	public TrialController(TrialService trials, CurrentUserService currentUser,
			@Value("${passform.guest-trial.session-timeout:PT24H}") Duration sessionTimeout) {
		this.trials = trials;
		this.currentUser = currentUser;
		this.sessionTimeout = sessionTimeout;
	}

	// 화면이 홈 버튼과 체험 중 표시를 정한다. active는 지금 세션이 켜진 체험 세션인지다.
	@GetMapping("/trial")
	public TrialStatus status() {
		return new TrialStatus(trials.enabled(), currentUser.findTrialUserId().isPresent());
	}

	// 체험 사용자를 만들고 이 브라우저를 그 사용자로 로그인시킨다. 꺼져 있으면 404, Google 로그인 세션이면 403이다.
	// 세션 고정을 막으려고 있던 세션은 버리고 새 세션(새 ID)에 보안 문맥을 저장한다. 체험 세션에서 다시 부르면 새 체험 사용자로 바뀐다.
	@PostMapping("/trial")
	@ResponseStatus(HttpStatus.CREATED)
	public TrialStartResponse start(HttpServletRequest request, HttpServletResponse response) {
		TrialStarted started = trials.start(currentUser.findGoogleUserId().orElse(null));
		HttpSession previous = request.getSession(false);
		if (previous != null) {
			previous.invalidate();
		}
		request.getSession(true).setMaxInactiveInterval(Math.toIntExact(sessionTimeout.toSeconds()));
		SecurityContext context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(CurrentUserService.trialAuthentication(started.userId()));
		SecurityContextHolder.setContext(context);
		contexts.saveContext(context, request, response);
		return new TrialStartResponse(started.formId());
	}

	public record TrialStatus(boolean enabled, boolean active) {
	}

	// 미리 만든 예시 폼이다.
	public record TrialStartResponse(UUID formId) {
	}

}

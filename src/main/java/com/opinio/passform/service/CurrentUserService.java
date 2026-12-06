package com.opinio.passform.service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import com.opinio.passform.repository.UserRepository;

// 현재 사용자를 얻는 한 곳이다. 세션은 있는데 User 행이 없으면 401이다.
// 이 예외는 advice를 지나 보안 필터의 401로 나간다.
@Service
public class CurrentUserService {

	// 체험 세션의 권한 이름(SPEC 4절, AC96). Google 로그인 세션에는 없다. 세션 절대 만료 필터도 이 이름으로 체험 세션을 뺀다.
	public static final String TRIAL_AUTHORITY = "TRIAL";

	private final UserRepository users;

	private boolean trialEnabled;

	private TrialActivity trialActivity;

	public CurrentUserService(UserRepository users) {
		this.users = users;
	}

	// 체험 스위치가 꺼지면 이미 만든 체험 세션도 로그인으로 보지 않는다.
	@Autowired
	public void setTrialEnabled(@Value("${passform.guest-trial.enabled:false}") boolean trialEnabled) {
		this.trialEnabled = trialEnabled;
	}

	// 체험 사용자의 마지막 요청 시각을 남긴다. 이 빈이 없는 시험 문맥에서는 남기지 않는다.
	@Autowired(required = false)
	public void setTrialActivity(TrialActivity trialActivity) {
		this.trialActivity = trialActivity;
	}

	// 체험을 시작한 세션에 저장할 인증 정보. 이름은 Google 로그인과 같이 users의 ID다.
	public static Authentication trialAuthentication(UUID userId) {
		return UsernamePasswordAuthenticationToken.authenticated(userId.toString(), null,
				List.of(new SimpleGrantedAuthority(TRIAL_AUTHORITY)));
	}

	// 공개 API용. 비로그인이면 빈 값이다. 스위치가 꺼진 뒤의 체험 세션도 비로그인이다.
	public Optional<UUID> findUserId() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || !authentication.isAuthenticated()
				|| authentication instanceof AnonymousAuthenticationToken) {
			return Optional.empty();
		}
		boolean trial = isTrial(authentication);
		if (trial && !trialEnabled) {
			return Optional.empty();
		}
		UUID userId = parse(authentication.getName());
		if (userId == null || !users.existsById(userId)) {
			throw noLogin();
		}
		if (trial && trialActivity != null) {
			trialActivity.touch(userId);
		}
		return Optional.of(userId);
	}

	// 지금 세션이 켜진 체험 세션이고 그 체험 사용자가 남아 있으면 그 사용자 ID다. 공개 조회(체험 폼을 볼 수 있는지, GET /trial)에 쓴다.
	// 공개 조회만 해도 활동으로 센다(마지막 요청 시각, 5분 억제는 TrialActivity). 지워진 체험 사용자의 세션이면 빈 값이다.
	public Optional<UUID> findTrialUserId() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (!trialEnabled || authentication == null || !authentication.isAuthenticated() || !isTrial(authentication)) {
			return Optional.empty();
		}
		UUID userId = parse(authentication.getName());
		if (userId == null || !users.existsById(userId)) {
			return Optional.empty();
		}
		if (trialActivity != null) {
			trialActivity.touch(userId);
		}
		return Optional.of(userId);
	}

	// 체험 세션이 아닌 로그인(Google) 세션이고 그 사용자가 남아 있으면 그 사용자 ID다. 체험 시작을 막을 때 쓴다.
	public Optional<UUID> findGoogleUserId() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || !authentication.isAuthenticated()
				|| authentication instanceof AnonymousAuthenticationToken || isTrial(authentication)) {
			return Optional.empty();
		}
		UUID userId = parse(authentication.getName());
		return userId != null && users.existsById(userId) ? Optional.of(userId) : Optional.empty();
	}

	private static boolean isTrial(Authentication authentication) {
		return authentication.getAuthorities()
			.stream()
			.anyMatch(authority -> TRIAL_AUTHORITY.equals(authority.getAuthority()));
	}

	// 로그인이 필요한 API용.
	public UUID requireUserId() {
		return findUserId().orElseThrow(CurrentUserService::noLogin);
	}

	private static UUID parse(String name) {
		try {
			return UUID.fromString(name);
		}
		catch (IllegalArgumentException e) {
			return null;
		}
	}

	static AuthenticationCredentialsNotFoundException noLogin() {
		return new AuthenticationCredentialsNotFoundException("로그인 필요");
	}

}

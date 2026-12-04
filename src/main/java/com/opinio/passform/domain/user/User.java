package com.opinio.passform.domain.user;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// email은 알림 수신용이며 Profile의 email과 다르다.
// 체험 사용자(SPEC 4절, AC96)는 oauth_provider가 guest인 행이다. 이메일은 받을 수 없는 자리표시이고 메일을 보내지 않는다.
@Entity
@Table(name = "users")
public class User {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	@Column(name = "user_id")
	private UUID id;

	@Column(nullable = false)
	private String name;

	@Column(nullable = false)
	private String email;

	@Column(name = "deadline_reminder", nullable = false)
	private boolean deadlineReminder;

	@Column(name = "oauth_provider", nullable = false)
	private String oauthProvider;

	@Column(name = "oauth_subject", nullable = false)
	private String oauthSubject;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	// 체험 사용자의 마지막 요청 시각. 몇 분에 한 번만 갱신한다. Google 사용자는 null이다.
	@Column(name = "last_active_at")
	private Instant lastActiveAt;

	public static final String GUEST_PROVIDER = "guest";

	public static final String GUEST_NAME = "체험 사용자";

	// 체험 사용자의 내 폼함·제출 내역에 들어갈 예시 폼을 소유하는 숨은 사용자. 로그인 세션을 만들지 않는다.
	private static final String HOST_NAME = "예시 제작자";

	private static final String HOST_SUBJECT_PREFIX = "host:";

	protected User() {
	}

	// 마감 알림의 기본값은 켬이다(SPEC 5절 109행).
	public User(String name, String email, String oauthProvider, String oauthSubject, Instant createdAt) {
		this.name = name;
		this.email = email;
		this.deadlineReminder = true;
		this.oauthProvider = oauthProvider;
		this.oauthSubject = oauthSubject;
		this.createdAt = createdAt;
	}

	// 체험 사용자. 사이트 마감 알림은 받도록 켜 두고, 메일은 발송 쪽에서 체험 사용자를 뺀다.
	// 이메일은 .invalid 최상위 도메인(RFC 2606)이라 어디로도 배달되지 않는다.
	public static User guest(String subject, Instant now) {
		User user = new User(GUEST_NAME, "guest+" + subject + "@passform.invalid", GUEST_PROVIDER, subject, now);
		user.lastActiveAt = now;
		return user;
	}

	// 체험 사용자 한 명마다 하나다. subject로 짝인 체험 사용자를 가리킨다.
	// 마지막 요청 시각을 두지 않아 삭제 작업이 따로 찾지 않고, 짝인 체험 사용자를 지울 때 함께 지운다(TrialPurger).
	public static User trialHost(UUID trialUserId, Instant now) {
		return new User(HOST_NAME, "host+" + trialUserId + "@passform.invalid", GUEST_PROVIDER, hostSubject(trialUserId),
				now);
	}

	public static String hostSubject(UUID trialUserId) {
		return HOST_SUBJECT_PREFIX + trialUserId;
	}

	public boolean isTrialHost() {
		return isGuest() && oauthSubject.startsWith(HOST_SUBJECT_PREFIX);
	}

	public boolean isGuest() {
		return GUEST_PROVIDER.equals(oauthProvider);
	}

	public void changeDeadlineReminder(boolean deadlineReminder) {
		this.deadlineReminder = deadlineReminder;
	}

	public UUID getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public String getEmail() {
		return email;
	}

	public boolean isDeadlineReminder() {
		return deadlineReminder;
	}

	public String getOauthProvider() {
		return oauthProvider;
	}

	public String getOauthSubject() {
		return oauthSubject;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getLastActiveAt() {
		return lastActiveAt;
	}

}

package com.opinio.passform.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.opinio.passform.domain.error.DomainException;
import com.opinio.passform.domain.error.ErrorCode;
import com.opinio.passform.domain.response.Answer;
import com.opinio.passform.domain.user.User;
import com.opinio.passform.repository.UserRepository;
import com.opinio.passform.service.FormService.CreateCommand;
import com.opinio.passform.service.FormService.UpdateCommand;
import com.opinio.passform.service.ProfileService.ProfileCommand;
import com.opinio.passform.service.TrialInboxForms.InboxForm;

// 공모전 기간 한정 로그인 없는 체험(SPEC 4절, AC96). 설정 passform.guest-trial.enabled가 켜져 있을 때만 시작할 수 있다.
// 시작하면 체험 사용자를 만들고, 예시 폼을 일반 폼 저장·배포 경로로 만든 뒤 가짜 응답 12건을 일반 제출 규칙으로 넣는다.
// 내 폼함·제출 내역·내 프로필도 미리 채운다(사람 결정 12/4): 짝인 예시 제작자가 예시 폼 4개를 배포하고, 체험 사용자가 그중 셋에
// 제출하고 하나는 작성 중으로 둔다. 프로필은 지어낸 값 하나다. 모두 일반 서비스 경로(제출·초안·프로필 검증)를 거친다.
// 한 트랜잭션이라 중간에 실패하면 아무것도 남지 않는다. 세션은 controller가 로그인 상태로 바꾼다.
@Service
public class TrialService {

	// 예시 폼의 마감. 체험 데이터는 마지막 요청 24시간 뒤에 지워지므로 그 안에 닫히지 않게 둔다.
	private static final Duration SAMPLE_DEADLINE = Duration.ofDays(7);

	private final boolean enabled;

	private final UserRepository users;

	private final FormService forms;

	// 내 프로필의 예시. 지어낸 값이다.
	private static final Map<String, Object> PROFILE = Map.of("name", "김체험", "student_id", "20260001", "department",
			"소프트웨어학과", "email", "trial-me@example.com");

	private final SubmissionService submissions;

	private final DraftService drafts;

	private final ProfileService profiles;

	private final Clock clock;

	public TrialService(@Value("${passform.guest-trial.enabled:false}") boolean enabled, UserRepository users,
			FormService forms, SubmissionService submissions, DraftService drafts, ProfileService profiles,
			Clock clock) {
		this.enabled = enabled;
		this.users = users;
		this.forms = forms;
		this.submissions = submissions;
		this.drafts = drafts;
		this.profiles = profiles;
		this.clock = clock;
	}

	public boolean enabled() {
		return enabled;
	}

	// 꺼져 있으면 없는 API와 같은 404다. Google로 로그인한 세션이면 403이다: 체험 세션으로 바꾸면 그 로그인이 끊기기 때문이다.
	// googleUserId는 지금 세션의 Google 로그인 사용자이고, 비로그인·체험 세션이면 null이다.
	@Transactional
	public TrialStarted start(UUID googleUserId) {
		if (!enabled) {
			throw new DomainException(ErrorCode.NOT_FOUND);
		}
		if (googleUserId != null) {
			throw new DomainException(ErrorCode.FORBIDDEN);
		}
		Instant now = clock.instant();
		UUID userId = users.saveAndFlush(User.guest(UUID.randomUUID().toString(), now)).getId();

		UUID formId = forms.create(new CreateCommand(userId, TrialSampleForm.definition(now.plus(SAMPLE_DEADLINE))))
			.formId();
		int version = forms.update(new UpdateCommand(userId, formId.toString(), Map.of("status", "open")))
			.definitionVersion();
		for (List<Answer> answers : TrialSampleForm.answers()) {
			submissions.submitTrialSample(new SubmitCommand(formId, null, version, answers, true, true, null));
		}
		fillInbox(userId, now);
		profiles.create(new ProfileCommand(userId, "학교", PROFILE));
		return new TrialStarted(userId, formId);
	}

	// 예시 제작자의 폼을 배포하고, 체험 사용자가 제출하거나(제출 내역·내 폼함 submitted) 작성 중으로 둔다(내 폼함 saved, 초안 있음).
	private void fillInbox(UUID userId, Instant now) {
		UUID hostId = users.saveAndFlush(User.trialHost(userId, now)).getId();
		for (InboxForm inbox : TrialInboxForms.all(now)) {
			UUID inboxFormId = forms.create(new CreateCommand(hostId, inbox.definition())).formId();
			int inboxVersion = forms.update(new UpdateCommand(hostId, inboxFormId.toString(), Map.of("status", "open")))
				.definitionVersion();
			if (inbox.submitted()) {
				submissions.submit(new SubmitCommand(inboxFormId, userId, inboxVersion, inbox.answers(), true, false));
			}
			else {
				drafts.save(userId, inboxFormId, inboxVersion, inbox.answers());
			}
		}
	}

	public record TrialStarted(UUID userId, UUID formId) {
	}

}

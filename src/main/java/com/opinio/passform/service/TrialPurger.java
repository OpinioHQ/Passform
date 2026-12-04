package com.opinio.passform.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.opinio.passform.domain.attachment.Attachment;
import com.opinio.passform.domain.user.User;
import com.opinio.passform.repository.AttachmentRepository;
import com.opinio.passform.repository.ExperienceRatingRepository;
import com.opinio.passform.repository.FormRepository;
import com.opinio.passform.repository.FormVersionRepository;
import com.opinio.passform.repository.NotificationRepository;
import com.opinio.passform.repository.ProfileRepository;
import com.opinio.passform.repository.ResponseRepository;
import com.opinio.passform.repository.SavedFormRepository;
import com.opinio.passform.repository.UserRepository;

// 체험 사용자 한 명의 데이터를 한 트랜잭션으로 지운다(SPEC 4절, AC96). TrialCleanupService가 부른다.
// 폼·버전·응답(예시 응답 포함)·첨부·내 폼함·알림·프로필·사용 경험 평가, 그리고 사용자 행이다. 지운 폼의 링크는 404가 된다.
// 기존 폼 삭제(FormDeletionService)는 로그인 응답자의 이력을 남기려고 폼 행을 남기지만, 체험 폼은 그 체험 사용자에게만 보여
// 남길 다른 사람의 이력이 없으므로 행까지 지운다. 그래야 사용자 행을 지울 수 있다(forms.owner_id 외래 키).
// 짝인 예시 제작자(User.trialHost)와 그 예시 폼도 같은 트랜잭션에서 먼저 지운다. 그 폼에 남긴 체험 사용자의 제출·내 폼함·알림도 함께 지워진다.
@Service
public class TrialPurger {

	private final UserRepository users;

	private final FormRepository forms;

	private final FormVersionRepository versions;

	private final ResponseRepository responses;

	private final AttachmentRepository attachments;

	private final SavedFormRepository savedForms;

	private final NotificationRepository notifications;

	private final ProfileRepository profiles;

	private final FileCleanup cleanup;

	private ExperienceRatingRepository ratings;

	public TrialPurger(UserRepository users, FormRepository forms, FormVersionRepository versions,
			ResponseRepository responses, AttachmentRepository attachments, SavedFormRepository savedForms,
			NotificationRepository notifications, ProfileRepository profiles, FileCleanup cleanup) {
		this.users = users;
		this.forms = forms;
		this.versions = versions;
		this.responses = responses;
		this.attachments = attachments;
		this.savedForms = savedForms;
		this.notifications = notifications;
		this.profiles = profiles;
		this.cleanup = cleanup;
	}

	// 모의 저장소만 붙인 시험 문맥에는 이 저장소가 없다. 그때는 평가 행을 지우지 않는다.
	@Autowired(required = false)
	public void setRatings(ExperienceRatingRepository ratings) {
		this.ratings = ratings;
	}

	// 지웠으면 true다. 사용자 행을 잠근 뒤 다시 본다: 그사이 새 요청이 있었거나 다른 실행이 이미 지웠으면 넘어간다.
	@Transactional
	public boolean purge(UUID userId, Instant cutoff) {
		User user = users.findByIdForUpdate(userId).orElse(null);
		// 예시 제작자는 따로 지우지 않는다. 짝인 체험 사용자가 아직 쓰는 중일 수 있다.
		if (user == null || !user.isGuest() || user.isTrialHost()
				|| (user.getLastActiveAt() != null && user.getLastActiveAt().isAfter(cutoff))) {
			return false;
		}
		List<String> keys = new ArrayList<>();
		users.findByOauthProviderAndOauthSubject(User.GUEST_PROVIDER, User.hostSubject(userId))
			.ifPresent(host -> deleteWithData(host, keys));
		deleteWithData(user, keys);
		// 체험 사용자는 파일을 올릴 수 없어 보통 비어 있다. 로그의 form_id 자리에는 사용자 ID가 남는다.
		cleanup.deleteAfterCommit(userId, keys);
		return true;
	}

	// 사용자가 만든 폼과 그 폼에 들어온 모든 것, 그리고 사용자 자신의 기록과 행을 지운다. 지울 파일 키는 keys에 모은다.
	private void deleteWithData(User user, List<String> keys) {
		UUID userId = user.getId();
		List<Attachment> files = attachments.findByFormOwnerId(userId);
		files.stream().filter(Attachment::isAvailable).forEach(file -> keys.add(file.getS3Key()));
		// 참조하는 쪽부터 지운다: 첨부 → 평가 → 알림·내 폼함 → 응답 → 버전 → 폼 → 프로필 → 사용자.
		attachments.deleteAllInBatch(files);
		if (ratings != null) {
			ratings.deleteByFormOwnerId(userId);
		}
		notifications.deleteByUserOrFormOwner(userId);
		savedForms.deleteByUserOrFormOwner(userId);
		responses.deleteByFormOwnerOrUserDraft(userId);
		// 체험 규칙상 생기지 않지만, 다른 사람의 폼에 낸 제출 응답이 있으면 지우지 않고 비로그인 응답으로 남긴다.
		responses.detachUser(userId);
		versions.deleteByFormOwnerId(userId);
		forms.deleteByOwnerId(userId);
		profiles.deleteByUserId(userId);
		users.delete(user);
	}

}

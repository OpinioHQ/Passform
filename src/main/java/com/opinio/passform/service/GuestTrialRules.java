package com.opinio.passform.service;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.opinio.passform.domain.form.Form;
import com.opinio.passform.domain.form.FormDefinition;
import com.opinio.passform.domain.user.User;
import com.opinio.passform.repository.FormRepository;
import com.opinio.passform.repository.ResponseRepository;
import com.opinio.passform.repository.UserRepository;

// TrialRules의 실제 구현(SPEC 4절, AC96). 체험 여부는 users.oauth_provider로만 판정한다.
// 체험 폼이 그 체험 사용자에게만 보이므로 다른 사람의 응답·내 폼함 항목이 체험 폼에 묶이지 않는다.
// 그래서 24시간 뒤 체험 데이터를 지워도 Google 사용자의 데이터와 실제 폼의 결과는 바뀌지 않는다(사람 결정 12/4).
// 예외로, 짝인 예시 제작자(User.trialHost)의 폼은 그 체험 사용자에게도 보이고 그 사용자의 응답·내 폼함에 묶인다.
// 내 폼함·제출 내역을 미리 채운 예시이며(사람 결정 12/4), 체험 사용자를 지울 때 예시 제작자와 함께 지운다.
@Service
public class GuestTrialRules implements TrialRules {

	private final UserRepository users;

	private final FormRepository forms;

	private final ResponseRepository responses;

	public GuestTrialRules(UserRepository users, FormRepository forms, ResponseRepository responses) {
		this.users = users;
		this.forms = forms;
		this.responses = responses;
	}

	@Override
	public boolean isTrialUser(UUID userId) {
		return userId != null && users.existsByIdAndOauthProvider(userId, User.GUEST_PROVIDER);
	}

	// 짝인 예시 제작자의 ID. 체험 사용자가 아니거나 예시 제작자가 없으면 비어 있다.
	private Optional<UUID> hostOf(UUID trialUserId) {
		return users.findByOauthProviderAndOauthSubject(User.GUEST_PROVIDER, User.hostSubject(trialUserId))
			.map(User::getId);
	}

	private boolean isHostFormOf(Form form, UUID userId) {
		return userId != null && hostOf(userId).map(form::isOwnedBy).orElse(false);
	}

	// 예시 제작자는 시작할 때 예시 폼을 한꺼번에 만들므로 폼 수 한도를 세지 않는다. 로그인 세션이 없어 직접 만들 수 없다.
	@Override
	public void requireFormSlot(UUID ownerId) {
		if (isTrialUser(ownerId) && !users.findById(ownerId).map(User::isTrialHost).orElse(false)
				&& forms.countByOwnerId(ownerId) >= FORM_LIMIT) {
			throw TrialRules.limitReached("forms");
		}
	}

	@Override
	public void requireNoUploads(UUID userId) {
		if (isTrialUser(userId)) {
			throw TrialRules.limitReached("uploads");
		}
	}

	@Override
	public void requireNoResponseFiles(UUID ownerId, Map<String, Object> definition) {
		boolean anyFiles = definition != null
				&& FormDefinition.from(definition).questions().stream().anyMatch(FormDefinition.Question::allowResponseFiles);
		if (anyFiles && isTrialUser(ownerId)) {
			throw TrialRules.limitReached("uploads");
		}
	}

	@Override
	public boolean sharesLink(UUID ownerId) {
		return !isTrialUser(ownerId);
	}

	@Override
	public boolean visibleTo(Form form, UUID viewerId) {
		return !isTrialUser(form.getOwnerId()) || form.isOwnedBy(viewerId) || isHostFormOf(form, viewerId);
	}

	@Override
	public UUID linkedUser(Form form, UUID userId) {
		if (userId == null || form.isOwnedBy(userId) || !isTrialUser(userId) || isHostFormOf(form, userId)) {
			return userId;
		}
		// 다른 체험 폼은 보이지 않으므로 여기 오는 폼은 실제 폼이다. 체험 데이터를 지울 때 실제 폼의 결과가 바뀌지 않게 연결하지 않는다.
		return null;
	}

	@Override
	public void requireSavable(Form form, UUID userId) {
		if (linkedUser(form, userId) == null && userId != null) {
			throw TrialRules.limitReached("saved_form");
		}
	}

	@Override
	public void requireResponseSlot(Form form) {
		if (isTrialUser(form.getOwnerId()) && responses.countAllSubmitted(form.getId()) >= RESPONSE_LIMIT) {
			throw TrialRules.limitReached("responses");
		}
	}

}

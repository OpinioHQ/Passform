package com.opinio.passform.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;

import com.opinio.passform.domain.error.DomainException;
import com.opinio.passform.domain.error.ErrorCode;
import com.opinio.passform.domain.form.ConsentItems;
import com.opinio.passform.domain.form.Form;
import com.opinio.passform.domain.form.FormPublishValidator;
import com.opinio.passform.domain.form.FormVersionId;
import com.opinio.passform.domain.template.ConsentNotices;
import com.opinio.passform.domain.template.ConsentTemplate;
import com.opinio.passform.repository.ConsentTemplateRepository;
import com.opinio.passform.repository.FormRepository;
import com.opinio.passform.repository.FormVersionRepository;

// 폼 공개 조회(SPEC 5절 198행). 응답자가 보는 정의는 최신 배포 버전에서, 운영 설정은 현재 값에서 읽는다(166행).
@Service
public class PublicFormService {

	private static final List<String> UNBRANCHED_MODES = List.of("one_question", "all_questions");

	private final FormRepository forms;

	private final FormVersionRepository versions;

	private final ConsentTemplateRepository consentTemplates;

	private final Clock clock;

	private TrialRules trialRules = TrialRules.NONE;

	public PublicFormService(FormRepository forms, FormVersionRepository versions,
			ConsentTemplateRepository consentTemplates, Clock clock) {
		this.forms = forms;
		this.versions = versions;
		this.consentTemplates = consentTemplates;
		this.clock = clock;
	}

	// 로그인 없는 체험(SPEC 4절, AC96). 주입되지 않는 시험 문맥에서는 NONE이다.
	@Autowired(required = false)
	public void setTrialRules(TrialRules trialRules) {
		this.trialRules = trialRules;
	}

	@Transactional(readOnly = true)
	public PublicFormView findBySlug(String slug) {
		return view(forms.findBySlug(slug), null);
	}

	@Transactional(readOnly = true)
	public PublicFormView findById(String formId) {
		return findById(formId, null);
	}

	// 체험 폼은 공유 링크가 없고 그 체험 사용자 본인에게만 보인다(SPEC 4절, AC96). trialViewerId는 체험 세션의 사용자 ID다.
	@Transactional(readOnly = true)
	public PublicFormView findById(String formId, UUID trialViewerId) {
		return view(forms.findById(FormService.parseId(formId)), trialViewerId);
	}

	private PublicFormView view(Optional<Form> found, UUID trialViewerId) {
		Form form = found
			.filter(candidate -> !candidate.isHiddenFromPublic() && trialRules.visibleTo(candidate, trialViewerId))
			.orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND));
		if (form.isClosedAt(clock.instant())) {
			throw new DomainException(ErrorCode.FORM_CLOSED);
		}
		return viewOfVersion(form, form.getDefinitionVersion());
	}

	// 배포 버전 하나를 응답 화면이 읽는 모양으로 만든다. 응답 초안이 작성 시작 버전의 문항을 보일 때도 쓴다(SPEC 5절 200행).
	// 마감 여부는 보지 않는다. 운영 설정(deadline)과 AI 요약 고지는 폼의 현재 값이다.
	PublicFormView viewOfVersion(Form form, int version) {
		Map<String, Object> definition = versions.findById(new FormVersionId(form.getId(), version))
			.orElseThrow(() -> new IllegalStateException("배포 버전의 정의가 없다"))
			.getDefinition();
		ConsentTemplate template = consentTemplates.findById((String) definition.get("consent_template_id"))
			.orElseThrow(() -> new IllegalStateException("배포 버전의 동의 템플릿이 없다"));

		String defaultMode = FormPublishValidator.defaultMode(definition);
		List<String> allowedModes = FormPublishValidator.hasBranchRules(definition) ? List.of(defaultMode)
				: UNBRANCHED_MODES;
		Consent consent = new Consent(ConsentItems.of(definition), template.getPurpose(), template.getRetention(),
				ConsentNotices.REFUSAL_NOTICE, form.getAiSummaryNotice());
		return new PublicFormView(form.getId(), version, (String) definition.get("title"),
				(String) definition.get("note"), definition.get("note_attachments"), form.getDeadline(),
				definition.get("sections"), new Display(defaultMode, allowedModes),
				(String) definition.get("payment_link"), consent, trialRules.isTrialUser(form.getOwnerId()));
	}

	// trial은 체험 사용자가 만든 폼인지다. 응답 화면이 "체험용 폼"을 표시한다(SPEC 4절, AC96).
	public record PublicFormView(UUID formId, int definitionVersion, String title, String note, Object noteAttachments,
			Instant deadline, Object sections, Display display, String paymentLink, Consent consent, boolean trial) {
	}

	public record Display(String defaultMode, List<String> allowedModes) {
	}

	public record Consent(List<String> items, String purpose, String retention, String refusalNotice,
			Map<String, Object> aiSummary) {
	}

}

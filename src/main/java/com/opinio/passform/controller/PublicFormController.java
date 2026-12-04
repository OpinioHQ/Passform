package com.opinio.passform.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.opinio.passform.service.CurrentUserService;
import com.opinio.passform.service.PublicFormService;
import com.opinio.passform.service.PublicFormService.PublicFormView;

// 폼 공개 조회(SPEC 5절 198행). 로그인이 필요 없다.
@RestController
public class PublicFormController {

	private final PublicFormService publicForms;

	private final CurrentUserService currentUser;

	public PublicFormController(PublicFormService publicForms, CurrentUserService currentUser) {
		this.publicForms = publicForms;
		this.currentUser = currentUser;
	}

	@GetMapping("/f/{slug}")
	public PublicFormView bySlug(@PathVariable String slug) {
		return publicForms.findBySlug(slug);
	}

	// 체험 폼은 공유 링크가 없고 그 체험 세션에서만 ID로 열린다(SPEC 4절, AC96).
	@GetMapping("/forms/{formId}")
	public PublicFormView byId(@PathVariable String formId) {
		return publicForms.findById(formId, currentUser.findTrialUserId().orElse(null));
	}

}

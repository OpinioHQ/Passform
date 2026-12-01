package com.opinio.passform.guard;

import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.http.HttpMethod;
import org.springframework.web.util.UrlPathHelper;

import jakarta.servlet.http.HttpServletRequest;

// 필터가 보는 경로 구분. 한도는 Content-Type이 아니라 경로로 나눈다(Content-Type을 바꿔 한도를 피하지 못하게).
// 경로는 Spring MVC가 컨트롤러를 고를 때와 같게 디코딩하고 세미콜론 뒤를 지운 값으로 본다.
final class GuardPaths {

	private static final UrlPathHelper PATHS = new UrlPathHelper();

	private static final Pattern SUBMISSION = Pattern.compile("/forms/[^/]+/responses");

	private static final Pattern EDIT = Pattern.compile("/me/responses/[^/]+");

	private static final Pattern CREATOR_ATTACHMENT = Pattern.compile("/forms/[^/]+(/questions/[^/]+)?/attachments");

	private GuardPaths() {
	}

	static String pathOf(HttpServletRequest request) {
		return PATHS.getPathWithinApplication(request);
	}

	// 응답 제출(POST /forms/{form_id}/responses). JSON·multipart 모두다.
	static boolean isSubmission(HttpServletRequest request) {
		return HttpMethod.POST.matches(request.getMethod()) && SUBMISSION.matcher(pathOf(request)).matches();
	}

	// 경로의 form_id를 문자열 그대로 꺼낸다. DB를 조회하지 않는다.
	static String formIdOf(HttpServletRequest request) {
		String path = pathOf(request);
		return path.substring("/forms/".length(), path.length() - "/responses".length());
	}

	// 응답 제출·수정(POST /forms/{form_id}/responses, PATCH /me/responses/{response_id}).
	static boolean isResponseUpload(HttpServletRequest request) {
		return isSubmission(request)
				|| (HttpMethod.PATCH.matches(request.getMethod()) && EDIT.matcher(pathOf(request)).matches());
	}

	// 제작자 첨부 업로드. 한도를 바꾸지 않는다(SPEC 5절, 제작자 첨부는 계정 500MB만 적용).
	static boolean isCreatorAttachment(HttpServletRequest request) {
		return HttpMethod.POST.matches(request.getMethod()) && CREATOR_ATTACHMENT.matcher(pathOf(request)).matches();
	}

	static boolean isMultipart(HttpServletRequest request) {
		String type = request.getContentType();
		return type != null && type.toLowerCase(Locale.ROOT).startsWith("multipart/");
	}

}

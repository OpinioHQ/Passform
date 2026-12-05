package com.opinio.passform.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.opinio.passform.domain.response.Answer;

// 체험을 시작할 때 만드는 예시 폼과 가짜 응답 12건(SPEC 4절, AC96).
// 문항은 README 사용자 가이드 5절 "만들어 볼 문항", 답은 6절 예시 답 A·B·C를 바탕으로 섞은 지어낸 값이다. 실제 개인정보가 아니다.
final class TrialSampleForm {

	static final String TITLE = "예시 동아리 지원서";

	private TrialSampleForm() {
	}

	// 폼 정의(form.schema.json). AI 요약을 켜고, 응답자가 제출 후 수정·취소할 수 있게 둔다.
	static Map<String, Object> definition(Instant deadline) {
		Map<String, Object> settings = new LinkedHashMap<>();
		settings.put("editable", true);
		settings.put("cancellable", true);
		settings.put("response_limit", null);
		settings.put("display", Map.of("default_mode", "one_question"));
		settings.put("ai_summary", Map.of("enabled", true));

		List<Object> questions = List.of(
				question("q1", "이름", "short_answer", List.of(), true, "name", "name"),
				question("q2", "학과", "multiple_choice", List.of("소프트웨어학과", "경영학과", "기타"), true, null, null),
				question("q3", "학년", "multiple_choice", List.of("1학년", "2학년", "3학년", "4학년"), true, null, null),
				question("q4", "연락 이메일", "short_answer", List.of(), true, "email", "email"),
				question("q5", "지원 분야", "multiple_choice", List.of("개발", "홍보", "기획"), true, null, null),
				question("q6", "면접 가능 시간", "checkbox", List.of("평일 오후", "평일 저녁", "주말 오후"), true, null, null),
				question("q7", "지원 동기", "long_answer", List.of(), true, null, null),
				question("q8", "동아리에 바라는 점", "long_answer", List.of(), false, null, null));

		Map<String, Object> definition = new LinkedHashMap<>();
		definition.put("title", TITLE);
		definition.put("note", "체험용 예시 폼이에요. 들어 있는 응답 12건은 모두 지어낸 값이에요.");
		definition.put("deadline", deadline.toString());
		definition.put("settings", settings);
		definition.put("payment_link", null);
		definition.put("consent_template_id", "consent_default");
		definition.put("note_attachments", List.of());
		definition.put("sections", List.of(Map.of("section_id", "s1", "title", "", "questions", questions)));
		return definition;
	}

	static Map<String, Object> question(String id, String note, String type, List<String> options,
			boolean required, String inputFormat, String profileKey) {
		Map<String, Object> question = new LinkedHashMap<>();
		question.put("question_id", id);
		question.put("template_id", null);
		question.put("question_note", note);
		question.put("question_type", type);
		question.put("options", options);
		question.put("required", required);
		if (inputFormat != null) {
			question.put("input_format", Map.of("kind", inputFormat));
		}
		question.put("profile_key", profileKey);
		question.put("attachments", List.of());
		question.put("branch_rules", List.of());
		return question;
	}

	private record Sample(String name, String department, String grade, String field, List<String> times,
			String motivation, String wish) {
	}

	private static final List<Sample> SAMPLES = List.of(
			new Sample("김예시", "소프트웨어학과", "2학년", "개발", List.of("평일 저녁", "주말 오후"),
					"팀 프로젝트로 실제 서비스를 만들어 보고 싶어서 지원했습니다.", "스터디 일정을 미리 알려 주시면 좋겠습니다."),
			new Sample("이예시", "경영학과", "3학년", "홍보", List.of("평일 오후"),
					"동아리 행사를 알리는 홍보물을 직접 만들어 보고 싶습니다.", ""),
			new Sample("박예시", "소프트웨어학과", "1학년", "기획", List.of("주말 오후"),
					"프로젝트 경험을 쌓고 기획 역량을 키우고 싶습니다.", "면접 시간을 미리 알려 주세요."),
			new Sample("최예시", "소프트웨어학과", "2학년", "개발", List.of("평일 저녁"),
					"혼자 공부하던 웹 개발을 다른 사람들과 함께 해 보고 싶어서 지원했습니다.", "정기 모임은 저녁 시간이면 좋겠습니다."),
			new Sample("정예시", "기타", "4학년", "기획", List.of("평일 오후", "주말 오후"),
					"프로젝트 경험을 쌓아 포트폴리오를 만들고 싶습니다.", ""),
			new Sample("강예시", "경영학과", "1학년", "홍보", List.of("주말 오후"),
					"SNS 홍보를 직접 기획하고 운영해 보고 싶습니다.", "홍보 자료를 함께 만드는 시간이 있으면 좋겠습니다."),
			new Sample("조예시", "소프트웨어학과", "3학년", "개발", List.of("평일 오후", "평일 저녁"),
					"다양한 학과 사람들과 협업하며 실제 서비스를 만들어 보고 싶습니다.", "스터디 일정을 미리 공유해 주세요."),
			new Sample("윤예시", "경영학과", "2학년", "기획", List.of("평일 저녁"),
					"사용자 인터뷰부터 기획까지 전 과정을 경험해 보고 싶습니다.", ""),
			new Sample("장예시", "소프트웨어학과", "1학년", "개발", List.of("주말 오후"),
					"팀 프로젝트 경험을 쌓고 개발 실력을 키우고 싶습니다.", "면접 일정을 일찍 알려 주시면 좋겠습니다."),
			new Sample("임예시", "기타", "3학년", "홍보", List.of("평일 오후"),
					"동아리 활동을 기록하고 알리는 콘텐츠를 만들고 싶습니다.", "활동 사진을 모아 두는 공간이 있으면 좋겠습니다."),
			new Sample("한예시", "소프트웨어학과", "4학년", "기획", List.of("평일 저녁", "주말 오후"),
					"아이디어를 서비스로 만들어 보는 경험을 하고 싶습니다.", ""),
			new Sample("오예시", "경영학과", "2학년", "개발", List.of("평일 오후"),
					"선배들과 함께 프로젝트를 하며 배우고 싶습니다.", "선후배 교류 행사가 있으면 좋겠습니다."));

	// 응답 12건의 답. 이메일은 test-a@example.com부터 test-l@example.com까지다.
	static List<List<Answer>> answers() {
		List<List<Answer>> all = new ArrayList<>();
		for (int i = 0; i < SAMPLES.size(); i++) {
			Sample sample = SAMPLES.get(i);
			List<Answer> answers = new ArrayList<>(List.of(new Answer("q1", sample.name()),
					new Answer("q2", sample.department()), new Answer("q3", sample.grade()),
					new Answer("q4", "test-" + (char) ('a' + i) + "@example.com"), new Answer("q5", sample.field()),
					new Answer("q6", sample.times()), new Answer("q7", sample.motivation())));
			if (!sample.wish().isEmpty()) {
				answers.add(new Answer("q8", sample.wish()));
			}
			all.add(answers);
		}
		return all;
	}

}

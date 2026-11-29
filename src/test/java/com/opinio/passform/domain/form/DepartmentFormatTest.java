package com.opinio.passform.domain.form;

import static com.opinio.passform.support.FormDefinitions.definition;
import static com.opinio.passform.support.FormDefinitions.formatted;
import static com.opinio.passform.support.FormDefinitions.section;
import static com.opinio.passform.support.FormDefinitions.text;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.opinio.passform.domain.error.DomainException;
import com.opinio.passform.domain.error.ErrorCode;
import com.opinio.passform.domain.form.FormDefinition.Question;
import com.opinio.passform.domain.response.Answer;
import com.opinio.passform.service.FormSchemaValidator;

import tools.jackson.databind.json.JsonMapper;

// 학과 입력 형식(input_format.kind: department)의 저장·동의 항목·개인정보 판정·스키마. AC13, AC73, AGENTS 3절 1항.
class DepartmentFormatTest {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	@SafeVarargs
	private static List<Question> questions(Map<String, Object>... questions) {
		return FormDefinition.from(definition("one_question", List.of(section("s1", questions)))).questions();
	}

	@Test
	void AC73_학과는_앞뒤_공백만_지워_저장한다() {
		assertThat(AnswerValidator.validate(questions(formatted("q1", true, "department")),
				List.of(new Answer("q1", "  소프트웨어학과 "))))
			.containsExactly(new Answer("q1", "소프트웨어학과"));
	}

	@Test
	void AC73_학과는_다른_패턴을_검사하지_않는다() {
		assertThat(AnswerValidator.validate(questions(formatted("q1", true, "department")),
				List.of(new Answer("q1", "AI·데이터 융합 전공 2"))))
			.containsExactly(new Answer("q1", "AI·데이터 융합 전공 2"));
	}

	@Test
	void AC73_필수_학과_문항에_공백만_내면_required_missing이다() {
		assertThatThrownBy(() -> AnswerValidator.validate(questions(formatted("q1", true, "department")),
				List.of(new Answer("q1", "   "))))
			.isInstanceOfSatisfying(DomainException.class, e -> {
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.REQUIRED_MISSING);
				assertThat(e.getDetails()).containsEntry("question_ids", List.of("q1"));
			});
	}

	@Test
	void AC13_학과_형식_문항이_둘이어도_동의_항목에_학과가_한_번만_나온다() {
		Map<String, Object> first = formatted("q1", true, "department");
		first.put("profile_key", "department");
		Map<String, Object> copy = formatted("q2", false, "department");
		copy.put("profile_key", "department");

		List<String> items = ConsentItems
			.of(definition("one_question", List.of(section("s1", formatted("q0", true, "name"), first, text("q3", false), copy))));

		assertThat(items).containsExactly("이름", "학과", "문항별 응답 내용");
	}

	@Test
	void 학과_형식_문항은_profile_key가_없어도_개인정보_문항이다() {
		VersionQuestions withoutKey = VersionQuestions.of(1,
				definition("one_question", List.of(section("s1", formatted("q1", false, "department")))));
		Map<String, Object> keyed = formatted("q1", false, "department");
		keyed.put("profile_key", "department");
		VersionQuestions withKey = VersionQuestions.of(1, definition("one_question", List.of(section("s1", keyed))));

		assertThat(withoutKey.questions().get(0).personal()).isTrue();
		assertThat(withoutKey.questions().get(0).isSummarizable()).isFalse();
		assertThat(withKey.questions().get(0).personal()).isTrue();
	}

	@Test
	void 스키마가_학과_형식을_받고_목록에_없는_형식은_거부한다() {
		new FormSchemaValidator().validate(definitionWithKind("department"));

		assertThatThrownBy(() -> new FormSchemaValidator().validate(definitionWithKind("major")))
			.isInstanceOfSatisfying(DomainException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SCHEMA_INVALID));
	}

	private static Object definitionWithKind(String kind) {
		return JSON.readValue("""
				{
				  "title": "가상 신청", "note": "", "deadline": null,
				  "settings": {"editable": false, "cancellable": false, "response_limit": null,
				    "display": {"default_mode": "all_questions"}},
				  "payment_link": null, "consent_template_id": "consent_default", "note_attachments": [],
				  "sections": [{"section_id": "s1", "title": "기본", "questions": [
				    {"question_id": "q1", "template_id": null, "question_note": "학과", "question_type": "short_answer",
				     "options": [], "required": true, "input_format": {"kind": "%s"}, "profile_key": "department",
				     "attachments": [], "branch_rules": []}
				  ]}]
				}
				""".formatted(kind), Map.class);
	}

}

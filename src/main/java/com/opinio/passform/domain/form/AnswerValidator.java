package com.opinio.passform.domain.form;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import com.opinio.passform.domain.error.DomainException;
import com.opinio.passform.domain.error.ErrorCode;
import com.opinio.passform.domain.form.FormDefinition.Question;
import com.opinio.passform.domain.response.Answer;

// 경로 위 문항의 답을 검증하고 저장할 값으로 바꾼다. 오류에는 문항 ID만 담고 답 값은 담지 않는다.
// 검사 순서: 값 모양 → 필수 → 선택지 → 입력 형식 → 글자 수. 같은 오류의 문항은 정의 순서로 모두 담는다.
public final class AnswerValidator {

	// 제작자가 글자 수를 정하지 않아도 걸리는 서버 기본 상한(보안 감사 H-1). 화면(answerCheck.ts)도 같은 값을 쓴다.
	public static final int SHORT_ANSWER_LIMIT = 1_000;

	public static final int LONG_ANSWER_LIMIT = 20_000;

	private AnswerValidator() {
	}

	// 받은 답을 문항별로 묶는다. 폼에 없거나 경로 밖인 문항의 답은 여기서 버려 어떤 검사도 받지 않는다.
	public static List<Answer> validate(List<Question> onPath, List<Answer> submitted) {
		return validate(onPath, submitted, Map.of());
	}

	// 제출 후 수정용. stored는 저장된 답(question_id → 값)이다. 저장된 답과 글자까지 같은 답에는 기본 상한을 걸지 않는다.
	// 기본 상한을 넣기 전에 긴 답을 낸 응답자가 다른 문항을 고칠 수 있게 하기 위해서다. 제작자가 정한 상한은 모든 답에 건다.
	public static List<Answer> validate(List<Question> onPath, List<Answer> submitted, Map<String, Object> stored) {
		Map<String, List<Answer>> byQuestion = new LinkedHashMap<>();
		onPath.forEach(question -> byQuestion.put(question.questionId(), new ArrayList<>()));
		for (Answer answer : submitted) {
			List<Answer> sameQuestion = byQuestion.get(answer.questionId());
			if (sameQuestion != null) {
				sameQuestion.add(answer);
			}
		}

		reject(ErrorCode.INVALID_REQUEST, onPath, question -> !wellFormed(question, byQuestion.get(question.questionId())));
		Map<String, Answer> answers = new LinkedHashMap<>();
		for (Question question : onPath) {
			List<Answer> sameQuestion = byQuestion.get(question.questionId());
			if (!sameQuestion.isEmpty() && present(question, sameQuestion.get(0))) {
				answers.put(question.questionId(), sameQuestion.get(0));
			}
		}

		reject(ErrorCode.REQUIRED_MISSING, onPath,
				question -> question.required() && !answers.containsKey(question.questionId()));
		List<Question> answered = onPath.stream().filter(question -> answers.containsKey(question.questionId())).toList();
		reject(ErrorCode.INVALID_OPTION, answered,
				question -> (question.isCheckbox() || question.isSingleChoice())
						&& !question.options().containsAll(rawValues(answers.get(question.questionId()))));
		reject(ErrorCode.INVALID_INPUT_FORMAT_VALUE, answered,
				question -> question.inputFormatKind() != null && normalize(question.inputFormatKind(),
						(String) answers.get(question.questionId()).value()).isEmpty());
		reject(ErrorCode.CHARACTER_LIMIT_EXCEEDED, answered, question -> {
			Object value = answers.get(question.questionId()).value();
			Integer limit = characterLimit(question, value.equals(stored.get(question.questionId())));
			return limit != null && ((String) value).length() > limit;
		});

		return answered.stream().map(question -> saved(question, answers.get(question.questionId()))).toList();
	}

	// 제작자 값(character_limit)과 유형별 기본 상한 중 작은 값이다. 글자는 String.length()로 센다(AC53, 화면과 같은 기준).
	// unchanged면(수정 때 저장된 답과 같은 답) 제작자 값만 본다. 선택형은 상한이 없다.
	static Integer characterLimit(Question question, boolean unchanged) {
		Integer fallback = switch (String.valueOf(question.questionType())) {
			case "short_answer" -> SHORT_ANSWER_LIMIT;
			case "long_answer" -> LONG_ANSWER_LIMIT;
			default -> null;
		};
		Integer creator = question.characterLimit();
		if (unchanged || fallback == null) {
			return creator;
		}
		return creator == null ? fallback : Math.min(creator, fallback);
	}

	// 비운 답: null, 빈 문자열, 빈 배열. 주관식은 공백만 있어도 비운 답이다(AC73).
	// 선택형은 공백만 있는 값도 보낸 값으로 보고 선택지 검사에서 거부한다(SPEC 5절 199행 invalid_option).
	private static boolean present(Question question, Answer answer) {
		if (!question.isCheckbox() && !question.isSingleChoice()) {
			return !answer.values().isEmpty();
		}
		Object value = answer.value();
		if (value instanceof String text) {
			return !text.isEmpty();
		}
		if (value instanceof List<?> items) {
			return !items.isEmpty();
		}
		return value != null;
	}

	// 값 모양 검사를 지난 원본 값. 공백을 지우지 않는다.
	private static List<String> rawValues(Answer answer) {
		if (answer.value() instanceof List<?> items) {
			return items.stream().map(String.class::cast).toList();
		}
		return List.of((String) answer.value());
	}

	private static void reject(ErrorCode code, List<Question> questions, Predicate<Question> invalid) {
		List<String> ids = questions.stream().filter(invalid).map(Question::questionId).toList();
		if (!ids.isEmpty()) {
			throw new DomainException(code, Map.of("question_ids", ids));
		}
	}

	// 문항 유형에 맞는 값 모양인지 본다. null은 비운 답이다. 같은 문항의 답 두 개, checkbox 안의 같은 값은 받지 않는다.
	private static boolean wellFormed(Question question, List<Answer> sameQuestion) {
		if (sameQuestion.size() > 1) {
			return false;
		}
		if (sameQuestion.isEmpty() || sameQuestion.get(0).value() == null) {
			return true;
		}
		Object value = sameQuestion.get(0).value();
		if (!question.isCheckbox()) {
			return value instanceof String;
		}
		if (!(value instanceof List<?> items) || !items.stream().allMatch(String.class::isInstance)) {
			return false;
		}
		List<String> values = rawValues(sameQuestion.get(0));
		return new HashSet<>(values).size() == values.size();
	}

	private static Answer saved(Question question, Answer answer) {
		if (question.isCheckbox()) {
			return new Answer(question.questionId(), rawValues(answer));
		}
		String value = (String) answer.value();
		if (question.inputFormatKind() == null) {
			return new Answer(question.questionId(), value);
		}
		return new Answer(question.questionId(), normalize(question.inputFormatKind(), value).orElseThrow());
	}

	// SPEC 5절 171~174행의 kind별 규칙. 맞지 않으면 빈 값이다.
	static Optional<String> normalize(String kind, String value) {
		return switch (kind) {
			case "name", "address", "student_id", "department" -> Optional.of(value.strip());
			case "mobile_phone" -> digits(value).filter(AnswerValidator::validMobilePhone);
			case "landline_phone" -> digits(value).filter(number -> number.length() >= 9 && number.length() <= 11);
			case "email" -> Optional.of(value.strip()).filter(AnswerValidator::validEmail);
			case "date" -> Optional.of(value).filter(AnswerValidator::validDate);
			default -> throw new IllegalArgumentException("알 수 없는 입력 형식: " + kind);
		};
	}

	private static Optional<String> digits(String value) {
		String number = value.replaceAll("[\\s-]", "");
		return number.matches("[0-9]+") ? Optional.of(number) : Optional.empty();
	}

	private static boolean validMobilePhone(String number) {
		if (number.startsWith("010")) {
			return number.length() == 11;
		}
		return number.matches("01[16-9][0-9]{7,8}");
	}

	private static boolean validEmail(String email) {
		return email.matches("[^\\s@]+@[^\\s@.]+(\\.[^\\s@.]+)+");
	}

	private static boolean validDate(String date) {
		if (!date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
			return false;
		}
		try {
			LocalDate.parse(date);
			return true;
		}
		catch (DateTimeParseException e) {
			return false;
		}
	}

}

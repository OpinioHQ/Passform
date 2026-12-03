package com.opinio.passform.service.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.opinio.passform.domain.form.VersionQuestions;

// SPEC 5절 파서 출력 보정: 폼 제목으로 결과 전체를 부르는 요약에서는 제목의 낱말을 조건으로 되살리지 않는다(개선 회차 R1, e32).
// 파서가 조건을 빠뜨렸을 때 일부 응답만 물은 질문이 전체 요약으로 나가지 않는지를 함께 본다.
class TitleWordSummaryTest {

	private static final String TITLE = "진로 특강 행사 만족도 조사";

	private static final RequestContext EMPTY_SUMMARY = new RequestContext(List.of(), null, "summarize", null, null, null);

	private static List<VersionQuestions> form(String note, String... options) {
		return List.of(VersionQuestions.of(1, Map.of("sections", List.of(Map.of("section_id", "s1", "questions", List.of(
				Map.of("question_id", "q1", "question_note", note, "question_type", "multiple_choice", "options",
						List.of(options)),
				Map.of("question_id", "q2", "question_note", "좋았던 점", "question_type", "long_answer", "options",
						List.of())))))));
	}

	private static List<String> revived(String query, RequestContext parsed, List<VersionQuestions> versions,
			String... titles) {
		return QueryText.reviveDroppedConditions(query, parsed, versions, List.of(titles)).conditions();
	}

	@ParameterizedTest
	@ValueSource(strings = { "행사 결과 전체 요약해줘", "행사의 결과 요약해줘", "진로 특강 결과 요약해줘", "만족도조사 결과 정리해줘", "행사 전체 요약해줘" })
	void 폼_제목으로_결과_전체를_부르면_되살리지_않는다(String query) {
		assertThat(revived(query, EMPTY_SUMMARY, form("학년", "1학년", "2학년"), TITLE)).isEmpty();
	}

	@ParameterizedTest
	@CsvSource({ "행사 1학년 결과 전체 요약해줘, 1학년", "행사 후기 결과 요약해줘, 후기", "행사만 결과 요약해줘, 행사만", "행사 아닌 결과 요약해줘, 행사 아닌",
			"행사 요약해줘, 행사", "행사 의견 전체 요약해줘, 행사", "오늘 행사 결과 요약해줘, 오늘" })
	void 다른_말이_남거나_결과_전체를_부르지_않으면_예전대로_되살린다(String query, String expected) {
		assertThat(revived(query, EMPTY_SUMMARY, form("학년", "1학년", "2학년"), TITLE)).contains(expected);
	}

	@Test
	void 제목_낱말이_선택지를_품으면_되살린다() {
		assertThat(revived("운영진 결과 전체 요약해줘", EMPTY_SUMMARY, form("희망 역할", "기획", "운영", "홍보"), "교내 행사 운영진 지원"))
			.containsExactly("운영진");
	}

	@Test
	void 제목_낱말이_문항_문구에_있으면_되살린다() {
		assertThat(revived("참석 결과 전체 요약해줘", EMPTY_SUMMARY, form("행사에 참석하나요?", "예", "아니요"), "행사 참석 신청"))
			.containsExactly("참석");
	}

	@Test
	void 일부_버전_제목에만_있는_낱말은_되살린다() {
		List<VersionQuestions> versions = new ArrayList<>(form("학년", "1학년"));

		assertThat(revived("가을 축제 결과 전체 요약해줘", EMPTY_SUMMARY, versions, "봄 축제 만족도 조사", "가을 축제 만족도 조사"))
			.containsExactly("가을", "축제");
		assertThat(revived("축제 결과 전체 요약해줘", EMPTY_SUMMARY, versions, "봄 축제 만족도 조사", "가을 축제 만족도 조사")).isEmpty();
	}

	// "학생"은 일반어지만 이 폼의 선택지이므로 파서가 빠뜨린 조건일 수 있다.
	@Test
	void 일반어와_같은_선택지가_원문에_있으면_되살려_되묻는다() {
		assertThat(revived("행사 학생 결과 전체 요약해줘", EMPTY_SUMMARY, form("구분", "학생", "직장인"), "학생 직장인 통합 행사 만족도"))
			.isNotEmpty();
	}

	@Test
	void 제목이_없거나_비면_되살린다() {
		assertThat(revived("행사 결과 전체 요약해줘", EMPTY_SUMMARY, form("학년", "1학년"))).containsExactly("행사");
		assertThat(revived("행사 결과 전체 요약해줘", EMPTY_SUMMARY, form("학년", "1학년"), "")).containsExactly("행사");
	}

	@Test
	void 요약이_아니거나_파서가_부정으로_읽었으면_되살린다() {
		List<VersionQuestions> versions = form("학년", "1학년");

		assertThat(revived("행사 결과 전체 몇 건", new RequestContext(List.of(), null, "count", null, null, null), versions, TITLE))
			.containsExactly("행사");
		assertThat(revived("행사 결과 전체 요약해줘", new RequestContext(List.of(), "not", "summarize", null, null, null), versions,
				TITLE))
			.containsExactly("행사");
	}

}

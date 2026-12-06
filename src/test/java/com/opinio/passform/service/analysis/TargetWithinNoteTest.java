package com.opinio.passform.service.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.opinio.passform.domain.form.VersionQuestions;
import com.opinio.passform.domain.form.VersionQuestions.Question;

import tools.jackson.databind.json.JsonMapper;

// SPEC 5절 target 규칙의 반대 방향(개선 회차 R3, 평가 케이스 e38): 완전 일치도, target 안의 문항 문구도 없을 때만
// 문항 문구 안에 target이 들어 있고 나머지가 조사·요청 말뿐인 문항으로 본다.
class TargetWithinNoteTest {

	private static Question text(String id, String note) {
		return new Question(id, note, "long_answer", List.of(), false);
	}

	private static List<VersionQuestions> form(Question... questions) {
		return List.of(new VersionQuestions(1, List.of(questions)));
	}

	private static List<String> resolve(String target, List<VersionQuestions> versions) {
		return List.copyOf(TargetMatching.resolve(target, versions).notes());
	}

	@Test
	@SuppressWarnings("unchecked")
	void e38_문항_문구_일부로_부르면_그_문항이다() throws IOException {
		Map<String, Object> seed = JsonMapper.builder()
			.build()
			.readValue(Files.readString(Path.of("evals/fixtures/form_eval_long_note.json")), Map.class);
		Map<String, Object> version = ((List<Map<String, Object>>) seed.get("form_versions")).get(0);
		List<VersionQuestions> versions = List.of(VersionQuestions.of(1, (Map<String, Object>) version.get("form")));

		assertThat(resolve("신청 동기", versions)).containsExactly("신청 동기를 적어 주세요");
	}

	@Test
	void 나머지가_조사와_요청_말뿐이면_그_문항이다() {
		assertThat(resolve("건의 사항", form(text("q1", "건의 사항이 있다면 자유롭게 남겨 주세요"))))
			.containsExactly("건의 사항이 있다면 자유롭게 남겨 주세요");
		assertThat(resolve("참여 소감", form(text("q1", "참여 소감을 기재해 주세요")))).containsExactly("참여 소감을 기재해 주세요");
		assertThat(resolve("자기소개", form(text("q1", "자기소개를 작성하세요")))).containsExactly("자기소개를 작성하세요");
		assertThat(resolve("지원 동기", form(text("q1", "지원 동기를 적어주세요")))).containsExactly("지원 동기를 적어주세요");
		assertThat(resolve("좋았던 점", form(text("q1", "좋았던 점은 무엇인가요?")))).containsExactly("좋았던 점은 무엇인가요?");
	}

	@Test
	void 나머지에_일반어나_다른_말이_남으면_찾지_못한_것이다() {
		assertThat(resolve("사항", form(text("q1", "건의 사항")))).isEmpty();
		assertThat(resolve("지원 동기", form(text("q1", "작년 지원 동기")))).isEmpty();
		assertThat(resolve("지원 동기", form(text("q1", "지원 동기와 각오")))).isEmpty();
		assertThat(resolve("활동", form(text("q1", "하고 싶은 활동")))).isEmpty();
		assertThat(resolve("행사", form(text("q1", "행사에서 좋았던 점")))).isEmpty();
		assertThat(resolve("신청", form(text("q1", "신청 동기를 적어 주세요")))).isEmpty();
	}

	@Test
	void 낱말_경계가_아니면_찾지_못한_것이다() {
		assertThat(resolve("지원 동기", form(text("q1", "재지원 동기를 적어 주세요")))).isEmpty();
		assertThat(resolve("지원 동기", form(text("q1", "지원 동기부여 방법을 적어 주세요")))).isEmpty();
	}

	@Test
	void target이_요청_말_일반어_선택지뿐이면_쓰지_않는다() {
		assertThat(resolve("주세요", form(text("q1", "신청 동기를 적어 주세요")))).isEmpty();
		assertThat(resolve("결과", form(text("q1", "결과를 적어 주세요")))).isEmpty();
		List<VersionQuestions> withOption = form(new Question("q1", "지원 분야", "multiple_choice", List.of("홍보", "기획"), false),
				text("q2", "홍보를 적어 주세요"));
		assertThat(resolve("홍보", withOption)).isEmpty();
	}

	@Test
	void 완전_일치가_있으면_그_문항만_쓴다() {
		assertThat(resolve("지원 동기", form(text("q1", "지원 동기"), text("q2", "지원 동기를 적어 주세요"))))
			.containsExactly("지원 동기");
	}

	@Test
	void 여러_문항이_걸리면_모두_돌려주고_되묻기_표가_판정한다() {
		assertThat(resolve("지원 동기", form(text("q1", "지원 동기를 적어 주세요"), text("q2", "지원 동기를 간단히 적어 주세요"))))
			.containsExactlyInAnyOrder("지원 동기를 적어 주세요", "지원 동기를 간단히 적어 주세요");
	}

	@Test
	void 개인정보_문항에_걸려도_요약_가능_문항으로_바꾸지_않는다() {
		Question phone = new Question("q1", "연락처를 적어 주세요", "short_answer", List.of(), true);
		List<VersionQuestions> versions = form(phone, text("q2", "신청 동기를 적어 주세요"));

		assertThat(resolve("연락처", versions)).containsExactly("연락처를 적어 주세요");
		assertThat(phone.isSummarizable()).isFalse();
	}

}

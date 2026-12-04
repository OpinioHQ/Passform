package com.opinio.passform.service;

import static com.opinio.passform.service.TrialSampleForm.question;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.opinio.passform.domain.response.Answer;

// 체험 사용자의 내 폼함·제출 내역을 미리 채우는 예시 폼 4개(SPEC 4절, AC96, 사람 결정 12/4).
// 짝인 예시 제작자(User.trialHost)가 소유한다. 딱딱한 행정 폼 둘과 이모지를 넣은 가벼운 폼 둘을 섞었다.
// 셋은 체험 사용자가 제출해 제출 내역에 남고, 하나는 마감이 하루 안으로 남은 작성 중 폼이라 사이트 마감 알림과 이어 쓰기를 보여 준다.
// 답은 모두 지어낸 값이고 개인정보 문항이 없다.
final class TrialInboxForms {

	private TrialInboxForms() {
	}

	// submitted가 false면 제출하지 않고 답을 작성 중 응답으로 저장한다.
	record InboxForm(Map<String, Object> definition, List<Answer> answers, boolean submitted) {
	}

	static List<InboxForm> all(Instant now) {
		return List.of(
				new InboxForm(definition("🍕 종강 파티 메뉴 투표", "종강 파티 메뉴를 골라 주세요. 가장 많이 나온 메뉴로 주문해요!",
						now.plus(Duration.ofDays(3)),
						List.of(question("q1", "메인 메뉴", "multiple_choice", List.of("🍕 피자", "🍗 치킨", "🌶️ 마라탕", "🍣 초밥"),
								true, null, null),
								question("q2", "같이 먹고 싶은 것", "checkbox", List.of("🥤 콜라", "🍟 감자튀김", "🍰 케이크"), false,
										null, null),
								question("q3", "파티 때 하고 싶은 게임", "short_answer", List.of(), false, null, null))),
						List.of(new Answer("q1", "🍗 치킨"), new Answer("q2", List.of("🥤 콜라", "🍰 케이크")),
								new Answer("q3", "마피아 게임")),
						true),
				new InboxForm(definition("2026 겨울 계절학기 수강 신청 확인서", "신청 내역을 확인한 뒤 제출해 주세요. 제출 후에는 학과 사무실에서 처리합니다.",
						now.plus(Duration.ofDays(10)),
						List.of(question("q1", "신청 과목", "multiple_choice", List.of("자료구조", "선형대수", "글쓰기와 소통"), true,
								null, null),
								question("q2", "수강 방식", "multiple_choice", List.of("대면", "온라인"), true, null, null),
								question("q3", "비고", "long_answer", List.of(), false, null, null))),
						List.of(new Answer("q1", "자료구조"), new Answer("q2", "대면")), true),
				new InboxForm(definition("중앙도서관 열람실 이용 만족도 조사", "열람실 운영 개선을 위한 조사입니다. 응답은 통계로만 사용합니다.",
						now.plus(Duration.ofDays(14)),
						List.of(question("q1", "열람실 이용 빈도", "multiple_choice", List.of("주 1회 미만", "주 1~3회", "주 4회 이상"),
								true, null, null),
								question("q2", "전반적인 만족도", "multiple_choice", List.of("매우 불만족", "불만족", "만족", "매우 만족"),
										true, null, null),
								question("q3", "개선했으면 하는 점", "long_answer", List.of(), false, null, null))),
						List.of(new Answer("q1", "주 1~3회"), new Answer("q2", "만족"),
								new Answer("q3", "시험 기간에는 운영 시간을 늘려 주세요.")),
						true),
				new InboxForm(definition("🎄 연말 마니또 참가 신청", "올해 마지막 이벤트! 마니또에게 줄 선물은 1만 원 안쪽으로 준비해요 🎁",
						now.plus(Duration.ofHours(20)),
						List.of(question("q1", "마니또에게 보일 닉네임", "short_answer", List.of(), true, null, null),
								question("q2", "받고 싶은 선물 스타일", "multiple_choice", List.of("🎁 실용적인 것", "😂 웃긴 것", "🍫 먹는 것"),
										true, null, null),
								question("q3", "마니또에게 한마디", "long_answer", List.of(), true, null, null))),
						List.of(new Answer("q1", "눈사람"), new Answer("q2", "🍫 먹는 것")), false));
	}

	// 예시 동아리 지원서와 같은 형식이다. AI 요약은 끄고 제출 후 수정·취소를 허용한다.
	private static Map<String, Object> definition(String title, String note, Instant deadline, List<Object> questions) {
		Map<String, Object> settings = new LinkedHashMap<>();
		settings.put("editable", true);
		settings.put("cancellable", true);
		settings.put("response_limit", null);
		settings.put("display", Map.of("default_mode", "one_question"));
		settings.put("ai_summary", Map.of("enabled", false));

		Map<String, Object> definition = new LinkedHashMap<>();
		definition.put("title", title);
		definition.put("note", note);
		definition.put("deadline", deadline.toString());
		definition.put("settings", settings);
		definition.put("payment_link", null);
		definition.put("consent_template_id", "consent_default");
		definition.put("note_attachments", List.of());
		definition.put("sections", List.of(Map.of("section_id", "s1", "title", "", "questions", questions)));
		return definition;
	}

}

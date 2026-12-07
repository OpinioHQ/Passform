package com.opinio.passform.llm;

// 용도별 출력 토큰 상한(max_output_tokens, F28). 넘으면 응답이 incomplete로 와서 실패로 처리한다(OpenAiClient).
// 값은 추정 최악 출력의 4배 이상으로 사람이 정했다(2026-12-01, 이슈 #192). 한글 1글자 1토큰, 문항 ID q_<uuid> 약 25토큰으로 잡았다.
final class LlmOutputLimits {

	// 500자 질문이 conditions·target·topic에 거의 그대로 복사될 때 약 650토큰 → 4.6배.
	static final int PARSE_QUERY = 3_000;

	// 조건·버전 한 칸 35~85토큰. 5조건×5버전, 긴 선택지에서 약 2,100토큰 → 약 4배.
	static final int MATCH_CONDITIONS = 8_000;

	// 50건 묶음 × 한 건 약 25토큰({"key":"a49","label":15자}) ≈ 1,260토큰 → 4.8배.
	static final int CLASSIFY_THEMES = 6_000;

	// 주제 목록만 돌려받는다. 요청대로면 5개 × 15자 ≈ 100토큰. 넘침(관찰 최대 6개)과 이름 상한 30자를 잡아도
	// 6개 × 30자 + 괄호·따옴표 ≈ 200토큰 → 5배(개선 회차 R4, 2026-12-08).
	static final int SELECT_THEMES = 1_000;

	// 한국어 1~2문장(약 200자) ≈ 210토큰 → 4.8배. summarize_theme·summarize_topic 공통.
	static final int SUMMARIZE = 1_000;

	private LlmOutputLimits() {
	}

}

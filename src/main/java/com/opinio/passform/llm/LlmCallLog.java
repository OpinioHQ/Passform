package com.opinio.passform.llm;

import java.util.ArrayList;
import java.util.List;

// 분석 요청 한 건 안에서 일어난 LLM·임베딩 호출을 모은다(추적 기록, ARCHITECTURE 8절).
// 분석 요청이 열고 닫는다. 열린 수집이 없는 스레드(내보내기, evals 등)에서는 보고를 버린다.
// 분석 경로는 한 스레드에서만 LLM을 부르므로 스레드별로 둔다.
public final class LlmCallLog {

	private static final ThreadLocal<List<Call>> CURRENT = new ThreadLocal<>();

	private LlmCallLog() {
	}

	// 토큰은 응답에 없으면 null이다. error는 실패한 호출의 예외 클래스 이름(또는 not_configured·empty_response,
	// 출력 상한에 걸려 잘린 응답은 incomplete)이고 성공이면 null이다.
	public record Call(String purpose, String model, long elapsedMs, Integer inputTokens, Integer outputTokens,
			Integer totalTokens, String error) {
	}

	public static void open() {
		CURRENT.set(new ArrayList<>());
	}

	// 모은 호출을 돌려주고 수집을 닫는다. 열려 있지 않았으면 빈 목록이다.
	public static List<Call> close() {
		List<Call> calls = CURRENT.get();
		CURRENT.remove();
		return calls == null ? List.of() : List.copyOf(calls);
	}

	static void report(Call call) {
		List<Call> calls = CURRENT.get();
		if (calls != null) {
			calls.add(call);
		}
	}

}

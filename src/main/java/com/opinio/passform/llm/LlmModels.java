package com.opinio.passform.llm;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

// 용도별 모델 ID. 추적 기록의 versions.models에 쓴다. 모델 ID의 원천은 각 호출 클래스의 상수다.
public final class LlmModels {

	private LlmModels() {
	}

	public static Map<String, String> byPurpose() {
		Map<String, String> models = new LinkedHashMap<>();
		models.put("parse_query", OpenAiQueryParser.MODEL);
		models.put("match_conditions", LlmConditionMatcher.MODEL);
		models.put("select_themes", ThemeClassifier.MODEL);
		models.put("classify_themes", ThemeClassifier.MODEL);
		models.put("summarize", SummaryWriter.MODEL);
		models.put("embedding", OpenAiClient.EMBEDDING_MODEL);
		return Collections.unmodifiableMap(models);
	}

}

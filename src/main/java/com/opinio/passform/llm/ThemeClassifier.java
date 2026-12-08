package com.opinio.passform.llm;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.opinio.passform.domain.analysis.RagSettings;
import com.opinio.passform.domain.analysis.ThemeTally;
import com.opinio.passform.domain.error.DomainException;
import com.opinio.passform.domain.error.ErrorCode;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// 답마다 주제 라벨 하나를 붙인다. 개수는 세지 않는다(AC87). 응답 ID 대신 짧은 키를 보낸다.
// 두 단계다. ① 답 전체를 보고 주제 목록(프롬프트는 상한-1개 이하로 요청, "기타" 제외)을 정한다.
// ② 묶음마다 그 목록이나 "기타"로만 라벨을 붙인다. 라벨은 스키마 enum으로 묶고 코드로도 다시 확인한다.
// ①이 상한보다 많이 내면 그대로 ②에 쓰고, 넘친 작은 주제는 ThemeTally가 "기타"로 합친다(사람이 정한 것 2026-12-08).
// ①이 빈 목록을 내면(답이 모두 지시문이거나 주제로 삼을 내용이 없음) ②를 부르지 않고 모든 답을 "기타"로 둔다(AC87, 사람이 정한 것 2026-12-08).
@Component
public class ThemeClassifier {

	static final String MODEL = "gpt-6-luna";

	private static final String SELECT_PROMPT_PATH = "response_analysis/prompts/select_themes.md";

	private static final String PROMPT_PATH = "response_analysis/prompts/classify_themes.md";

	// 주제 이름 상한. 프롬프트는 "2~15자"를 요청하지만, 조금 긴 이름 하나로 요청 전체가 503이 되지 않게 여유를 둔다(사람이 정한 것 2026-12-08).
	// 하한은 두지 않는다(짧은 이름도 데이터로는 문제없다).
	static final int THEME_MAX_CHARS = 30;

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final LlmClient client;

	private final int batchSize;

	private final int themeLimit;

	private final String selectPrompt;

	private final String prompt;

	public ThemeClassifier(LlmClient client, RagSettings settings) {
		this.client = client;
		this.batchSize = settings.classifyBatchSize();
		// "기타"도 한 종류로 세므로 일반 주제는 상한-1개까지다(ThemeTally).
		this.themeLimit = Math.max(settings.maxThemes() - 1, 1);
		this.selectPrompt = PromptData.promptOf(SELECT_PROMPT_PATH)
			.replace("{theme_limit}", String.valueOf(themeLimit));
		this.prompt = PromptData.promptOf(PROMPT_PATH);
	}

	// answers는 호출한 쪽의 ID → 가린 답이다. 보낸 ID마다 라벨 하나를 돌려준다.
	// 사람이 정한 것(2026-11-08): 라벨이 빠지거나 비면 재시도 없이 503이다.
	// 사람이 정한 것(2026-12-08): 주제 목록 출력의 꼴이 틀리거나(themes가 문자열 배열이 아님) 주제 이름이 잘못됐거나 목록 밖 라벨이 오면 재시도 없이 503이다.
	public Map<String, String> classify(String questionNote, Map<String, String> answers) {
		List<String> ids = new ArrayList<>(answers.keySet());
		List<String> themes = selectThemes(questionNote, ids, answers);
		if (themes.isEmpty()) {
			Map<String, String> others = new LinkedHashMap<>();
			ids.forEach(id -> others.put(id, ThemeTally.OTHER));
			return others;
		}
		Set<String> allowed = new LinkedHashSet<>(themes);
		allowed.add(ThemeTally.OTHER);
		Map<String, Object> schema = labelsSchema(List.copyOf(allowed));

		Map<String, String> labels = new LinkedHashMap<>();
		for (int start = 0; start < ids.size(); start += batchSize) {
			List<String> batch = ids.subList(start, Math.min(start + batchSize, ids.size()));
			Map<String, String> idByKey = new LinkedHashMap<>();
			List<Map<String, String>> items = items(batch, answers, idByKey);
			Map<String, String> output = parseLabels(client.respond(new LlmRequest("classify_themes", MODEL, prompt,
					input(questionNote, "themes", themes, items), "theme_labels", schema, 0.0,
					LlmOutputLimits.CLASSIFY_THEMES)));
			idByKey.forEach((key, id) -> {
				String label = output.get(key);
				if (label == null || !allowed.contains(label.strip())) {
					throw new DomainException(ErrorCode.LLM_UNAVAILABLE);
				}
				labels.put(id, label.strip());
			});
		}
		return labels;
	}

	// ① 답 전체로 주제 목록을 정한다. 묶음 크기와 관계없이 한 번만 부른다(답 수 상한은 SummaryService가 지킨다).
	private List<String> selectThemes(String questionNote, List<String> ids, Map<String, String> answers) {
		List<Map<String, String>> items = items(ids, answers, new LinkedHashMap<>());
		String output = client.respond(new LlmRequest("select_themes", MODEL, selectPrompt,
				input(questionNote, null, null, items), "theme_list", themesSchema(), 0.0,
				LlmOutputLimits.SELECT_THEMES));
		JsonNode root;
		try {
			root = JSON.readTree(output);
		}
		catch (JacksonException e) {
			throw new DomainException(ErrorCode.LLM_UNAVAILABLE);
		}
		// 빈 출력(모델 거절)·themes 누락·null·배열 아님은 "주제 없음"이 아니라 장애다. 검증된 빈 배열만 전부 기타로 간다.
		JsonNode raw = root == null || !root.isObject() ? null : root.get("themes");
		if (raw == null || !raw.isArray()) {
			throw new DomainException(ErrorCode.LLM_UNAVAILABLE);
		}
		Set<String> themes = new LinkedHashSet<>();
		for (JsonNode node : raw) {
			if (!node.isString()) {
				throw new DomainException(ErrorCode.LLM_UNAVAILABLE);
			}
			String theme = node.asString().strip();
			if (ThemeTally.OTHER.equals(theme)) {
				continue;
			}
			if (!validTheme(theme)) {
				throw new DomainException(ErrorCode.LLM_UNAVAILABLE);
			}
			themes.add(theme);
		}
		return List.copyOf(themes);
	}

	// 주제 이름은 ② 스키마의 enum과 요약 입력으로 다시 쓰이므로 데이터 영역 밖에 나가도 되는 꼴만 받는다.
	private static boolean validTheme(String theme) {
		if (theme.isEmpty() || theme.length() > THEME_MAX_CHARS) {
			return false;
		}
		return theme.codePoints().noneMatch(c -> c == '<' || c == '>' || Character.isISOControl(c));
	}

	private static List<Map<String, String>> items(List<String> ids, Map<String, String> answers,
			Map<String, String> idByKey) {
		List<Map<String, String>> items = new ArrayList<>();
		for (String id : ids) {
			String key = "a" + idByKey.size();
			idByKey.put(key, id);
			Map<String, String> item = new LinkedHashMap<>();
			item.put("key", key);
			item.put("text", answers.get(id));
			items.add(item);
		}
		return items;
	}

	private static String input(String questionNote, String themesTag, List<String> themes,
			List<Map<String, String>> items) {
		StringBuilder input = new StringBuilder(PromptData.block("question", questionNote)).append("\n");
		if (themesTag != null) {
			input.append(PromptData.block(themesTag, themes)).append("\n");
		}
		return input.append(PromptData.block("answers", items)).toString();
	}

	// 스키마 속성 순서가 실행마다 바뀌지 않게 LinkedHashMap으로 만든다(Map.of는 JVM마다 순서가 다르다).
	private static Map<String, Object> themesSchema() {
		Map<String, Object> properties = new LinkedHashMap<>();
		properties.put("themes", Map.of("type", "array", "items", Map.of("type", "string")));
		return objectSchema(properties);
	}

	private static Map<String, Object> labelsSchema(List<String> allowed) {
		Map<String, Object> item = new LinkedHashMap<>();
		item.put("key", Map.of("type", "string"));
		item.put("label", Map.of("type", "string", "enum", allowed));
		Map<String, Object> properties = new LinkedHashMap<>();
		properties.put("labels", Map.of("type", "array", "items", objectSchema(item)));
		return objectSchema(properties);
	}

	private static Map<String, Object> objectSchema(Map<String, Object> properties) {
		Map<String, Object> schema = new LinkedHashMap<>();
		schema.put("type", "object");
		schema.put("properties", properties);
		schema.put("required", List.copyOf(properties.keySet()));
		schema.put("additionalProperties", false);
		return schema;
	}

	private static Map<String, String> parseLabels(String output) {
		JsonNode labels;
		try {
			labels = JSON.readTree(output).path("labels");
		}
		catch (JacksonException e) {
			throw new DomainException(ErrorCode.LLM_UNAVAILABLE);
		}
		Map<String, String> byKey = new LinkedHashMap<>();
		for (JsonNode item : labels) {
			byKey.putIfAbsent(item.path("key").asString(""), item.path("label").asString(""));
		}
		return byKey;
	}

}

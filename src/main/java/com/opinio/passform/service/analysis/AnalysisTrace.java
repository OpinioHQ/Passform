package com.opinio.passform.service.analysis;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.opinio.passform.domain.analysis.ConditionMatch;
import com.opinio.passform.domain.analysis.ContactMasker;
import com.opinio.passform.domain.analysis.EvaluationResult;
import com.opinio.passform.domain.analysis.LiteralMatcher;
import com.opinio.passform.domain.analysis.SummaryUnavailableVersion;
import com.opinio.passform.domain.analysis.VersionCoverage;
import com.opinio.passform.domain.error.ErrorCode;
import com.opinio.passform.domain.form.VersionQuestions;
import com.opinio.passform.llm.LlmCallLog;
import com.opinio.passform.service.analysis.SummaryView.EvidenceView;
import com.opinio.passform.service.analysis.SummaryView.OptionStatsItem;
import com.opinio.passform.service.analysis.SummaryView.SummaryItem;
import com.opinio.passform.service.analysis.SummaryView.ThemeView;
import com.opinio.passform.service.analysis.SummaryView.ThemesItem;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

// 분석 요청 한 건의 추적 기록(ARCHITECTURE 8절). AnalysisService가 단계마다 채우고 끝에서 AnalysisTracer에 넘긴다.
// 남기지 않는 것(사람 결정, #182): 응답자가 쓴 글에서 나온 텍스트(응답 값, 근거 발췌, 주제·의견 요약문), 실제 사용자 식별자.
// 제작자가 쓴 질문·조건 문구는 전화번호·이메일을 가려 남긴다. 응답은 개수·길이·응답 ID·주제 라벨만 남긴다.
// 기록을 만들다 실패해도 분석 응답은 바뀌지 않는다. 그 요청의 기록만 버린다.
final class AnalysisTrace {

	private static final Logger log = LoggerFactory.getLogger(AnalysisTrace.class);

	private static final JsonMapper JSON = JsonMapper.builder()
		.propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
		.build();

	// 응답 ID·문항 ID처럼 가리면 안 되는 값의 키. 그 밖의 문자열은 제작자가 쓴 글로 보고 가린다.
	private static final Set<String> ID_KEYS = Set.of("question_id", "response_ids", "evidence_response_ids");

	private static final int MAX_ERROR_CHARS = 300;

	// 꺼져 있거나 기록하지 않는 경로(내보내기)에서 쓰는 빈 기록이다.
	static final AnalysisTrace OFF = new AnalysisTrace(null, null, null);

	private final AnalysisTracer tracer;

	private final UUID userId;

	private final ObjectNode root;

	private final ObjectNode stages;

	private final long started = System.nanoTime();

	private ErrorCode error;

	private boolean broken;

	private AnalysisTrace(AnalysisTracer tracer, UUID userId, ObjectNode root) {
		this.tracer = tracer;
		this.userId = userId;
		this.root = root;
		this.stages = root == null ? null : (ObjectNode) root.get("stages");
	}

	static AnalysisTrace start(AnalysisTracer tracer, UUID userId, UUID formId) {
		if (!tracer.enabled()) {
			return OFF;
		}
		try {
			ObjectNode root = JSON.createObjectNode();
			root.put("request_id", UUID.randomUUID().toString());
			root.put("ts", tracer.now().toString());
			root.put("form_id", formId.toString());
			root.putNull("user");
			root.putObject("input").putNull("kind");
			ObjectNode stages = root.putObject("stages");
			for (String stage : List.of("scope", "parse", "correction", "clarify", "match", "evaluate", "summary")) {
				stages.putNull(stage);
			}
			root.putNull("output");
			root.putArray("llm_calls");
			root.putNull("versions");
			root.putNull("latency_ms");
			root.putNull("error");
			LlmCallLog.open();
			return new AnalysisTrace(tracer, userId, root);
		}
		catch (RuntimeException e) {
			log.warn("analysis_trace_failed stage=start error={}", e.getClass().getSimpleName());
			return OFF;
		}
	}

	private boolean off() {
		return root == null || broken;
	}

	private void safely(String stage, Runnable action) {
		if (off()) {
			return;
		}
		try {
			action.run();
		}
		catch (RuntimeException e) {
			broken = true;
			log.warn("analysis_trace_failed stage={} error={}", stage, e.getClass().getSimpleName());
		}
	}

	static long since(long startedNanos) {
		return (System.nanoTime() - startedNanos) / 1_000_000;
	}

	// 본문을 검사하기 전. 형식 오류로 끝나면 이 값이 남는다. 본문 자체는 남기지 않는다.
	void received(String body) {
		safely("input", () -> {
			ObjectNode input = root.putObject("input");
			input.put("kind", "invalid");
			input.put("body_chars", body == null ? 0 : body.length());
		});
	}

	// 형식 검사를 통과한 본문.
	void input(JsonNode request) {
		safely("input", () -> {
			ObjectNode input = root.putObject("input");
			if (request.hasNonNull("query")) {
				input.put("kind", "query");
				input.put("query", ContactMasker.mask(request.get("query").asString()));
			}
			else {
				input.put("kind", "context");
				input.set("context", masked(request.get("context")));
			}
		});
	}

	void scope(boolean asksVersionScope, long startedNanos) {
		safely("scope", () -> {
			ObjectNode scope = stages.putObject("scope");
			scope.put("clarify", asksVersionScope);
			scope.put("elapsed_ms", since(startedNanos));
		});
	}

	// 파서 한 번의 결과. errors가 비면 output이 스키마에 맞은 것이다.
	void parseAttempt(JsonNode output, List<String> errors) {
		safely("parse", () -> {
			ObjectNode parse = stages.has("parse") && stages.get("parse").isObject() ? (ObjectNode) stages.get("parse")
					: stages.putObject("parse");
			parse.put("attempts", parse.path("attempts").asInt(0) + 1);
			if (errors.isEmpty()) {
				parse.set("output", masked(output));
				parse.putNull("failure");
			}
			else {
				parse.putNull("output");
				String failure = ContactMasker.mask(String.join("; ", errors));
				parse.put("failure", failure.length() > MAX_ERROR_CHARS ? failure.substring(0, MAX_ERROR_CHARS) + "…" : failure);
			}
		});
	}

	void parseDone(long startedNanos) {
		safely("parse", () -> {
			if (stages.get("parse").isObject()) {
				((ObjectNode) stages.get("parse")).put("elapsed_ms", since(startedNanos));
			}
		});
	}

	// 파서 출력에서 판정에 넘긴 context까지. applied는 실제로 값을 바꾼 보정 단계의 이름이다.
	void correction(boolean statistics, RequestContext parsed, Map<String, RequestContext> steps, RequestContext after) {
		safely("correction", () -> {
			ObjectNode correction = stages.putObject("correction");
			correction.put("statistics", statistics);
			ArrayNode applied = correction.putArray("applied");
			RequestContext previous = parsed;
			for (Map.Entry<String, RequestContext> step : steps.entrySet()) {
				if (!step.getValue().equals(previous)) {
					applied.add(step.getKey());
				}
				previous = step.getValue();
			}
			ArrayNode changed = correction.putArray("changed_keys");
			ObjectNode before = (ObjectNode) JSON.valueToTree(parsed);
			ObjectNode corrected = (ObjectNode) JSON.valueToTree(after);
			for (String key : List.of("conditions", "match", "operation", "sort", "target", "topic")) {
				if (!before.path(key).equals(corrected.path(key))) {
					changed.add(key);
				}
			}
			correction.set("after", masked(corrected));
		});
	}

	// at: scope(버전 범위) → parse(형식 오류 2회) → before_matching(매칭 전 판정) → after_matching(매칭 뒤 판정).
	void clarifyAt(String at) {
		safely("clarify", () -> stages.putObject("clarify").put("at", at));
	}

	// via: 그 (조건, 버전)이 글자 규칙으로 풀리면 rule, 아니면 llm(규칙으로 못 풀어 다음 매처가 낸 항목)이다.
	void match(List<ConditionMatch> matches, List<VersionQuestions> versions, long startedNanos) {
		safely("match", () -> {
			Map<Integer, VersionQuestions> byVersion = versions.stream()
				.collect(Collectors.toMap(VersionQuestions::formVersion, version -> version));
			ObjectNode match = stages.putObject("match");
			match.put("elapsed_ms", since(startedNanos));
			ArrayNode entries = match.putArray("entries");
			for (ConditionMatch entry : matches) {
				ObjectNode item = entries.addObject();
				item.put("condition", ContactMasker.mask(entry.condition()));
				item.put("form_version", entry.formVersion());
				item.put("question_id", entry.questionId());
				item.put("kind", entry.kind().name().toLowerCase(java.util.Locale.ROOT));
				item.put("option", entry.option() == null ? null : ContactMasker.mask(entry.option()));
				VersionQuestions version = byVersion.get(entry.formVersion());
				boolean rule = version != null && LiteralMatcher.match(entry.condition(), version).contains(entry);
				item.put("via", rule ? "rule" : "llm");
			}
		});
	}

	// 매처가 연결하지 못해 뺀 폼을 부르는 말(SPEC 5절). correction에는 매처에 보낸 조건이 그대로 남는다. match 뒤에만 부른다.
	void droppedFormNames(List<String> names) {
		safely("match", () -> {
			ArrayNode dropped = ((ObjectNode) stages.get("match")).putArray("dropped_form_names");
			names.forEach(name -> dropped.add(ContactMasker.mask(name)));
		});
	}

	void evaluate(EvaluationResult evaluation, long startedNanos) {
		safely("evaluate", () -> {
			ObjectNode evaluate = stages.putObject("evaluate");
			evaluate.put("elapsed_ms", since(startedNanos));
			evaluate.put("count", evaluation.count());
			evaluate.put("total_submitted_count", evaluation.coverage().totalSubmittedCount());
			evaluate.put("not_evaluable_count", evaluation.coverage().notEvaluableCount());
			ArrayNode byVersion = evaluate.putArray("not_evaluable_by_version");
			for (VersionCoverage version : evaluation.coverage().notEvaluableByVersion()) {
				ObjectNode item = byVersion.addObject();
				item.put("form_version", version.formVersion());
				item.put("response_count", version.responseCount());
				ArrayNode conditions = item.putArray("unavailable_conditions");
				version.unavailableConditions().forEach(condition -> conditions.add(ContactMasker.mask(condition)));
			}
			evaluate.put("response_id_count", evaluation.responseIds().size());
			ArrayNode ids = evaluate.putArray("response_ids");
			evaluation.responseIds().forEach(ids::add);
		});
	}

	// 요약의 구조만 남긴다. 요약문·발췌 대신 글자 수와 근거 응답 ID를 남긴다.
	void summary(SummaryService.Outcome outcome, long startedNanos) {
		safely("summary", () -> {
			SummaryView view = outcome.summary();
			ObjectNode summary = stages.putObject("summary");
			summary.put("elapsed_ms", since(startedNanos));
			summary.put("status", view.status());
			summary.put("excluded_no_consent_count", view.excludedNoConsentCount());
			ArrayNode items = summary.putArray("items");
			for (SummaryItem item : view.items()) {
				ObjectNode node = items.addObject();
				node.put("type", item.type());
				if (item instanceof ThemesItem themes) {
					node.put("target_question_id", themes.target().questionId());
					ArrayNode list = node.putArray("themes");
					for (ThemeView theme : themes.themes()) {
						ObjectNode themeNode = list.addObject();
						themeNode.put("label", theme.label());
						themeNode.put("count", theme.count());
						ArrayNode ids = themeNode.putArray("response_ids");
						theme.responseIds().forEach(ids::add);
						themeNode.set("evidence_response_ids", evidenceIds(theme.evidence()));
						themeNode.put("text_chars", theme.text() == null ? 0 : theme.text().codePointCount(0, theme.text().length()));
					}
				}
				else if (item instanceof OptionStatsItem options) {
					node.put("target_question_id", options.target().questionId());
					ArrayNode list = node.putArray("options");
					options.options().forEach(option -> list.addObject().put("label", ContactMasker.mask(option.label())).put("count", option.count()));
				}
			}
			if (view.topic() == null) {
				summary.putNull("topic");
			}
			else {
				ObjectNode topic = summary.putObject("topic");
				topic.put("query", ContactMasker.mask(view.topic().query()));
				topic.set("evidence_response_ids", evidenceIds(view.topic().evidence()));
				String text = view.topic().text();
				topic.put("text_chars", text == null ? 0 : text.codePointCount(0, text.length()));
			}
			ArrayNode unavailable = summary.putArray("summary_unavailable_by_version");
			for (SummaryUnavailableVersion version : outcome.unavailableVersions()) {
				unavailable.addObject().put("form_version", version.formVersion()).put("response_count", version.responseCount());
			}
		});
	}

	private static ArrayNode evidenceIds(List<EvidenceView> evidence) {
		ArrayNode ids = JSON.createArrayNode();
		evidence.forEach(item -> ids.add(item.responseId()));
		return ids;
	}

	void output(AnalyzeView view) {
		safely("output", () -> {
			ObjectNode output = root.putObject("output");
			output.put("status", view.status());
			if (view.clarify() != null) {
				output.put("operation", view.context() == null ? null : view.context().operation());
				output.putNull("count");
				output.put("reason", view.clarify().reason());
				ObjectNode clarify = stages.get("clarify").isObject() ? (ObjectNode) stages.get("clarify")
						: stages.putObject("clarify");
				clarify.put("reason", view.clarify().reason());
			}
			else {
				output.put("operation", view.result().operation());
				output.put("count", view.result().count());
				output.putNull("reason");
				stages.putNull("clarify");
			}
		});
	}

	void error(ErrorCode code) {
		this.error = code;
	}

	// 요청 끝에서 한 번 부른다. 기록이 꺼져 있으면 아무것도 하지 않는다.
	void finish() {
		if (root == null) {
			return;
		}
		List<LlmCallLog.Call> calls = LlmCallLog.close();
		if (broken) {
			return;
		}
		try {
			ArrayNode llmCalls = root.putArray("llm_calls");
			for (LlmCallLog.Call call : calls) {
				ObjectNode node = llmCalls.addObject();
				node.put("purpose", call.purpose());
				node.put("model", call.model());
				node.put("elapsed_ms", call.elapsedMs());
				node.put("input_tokens", call.inputTokens());
				node.put("output_tokens", call.outputTokens());
				node.put("total_tokens", call.totalTokens());
				node.put("error", call.error());
			}
			root.put("latency_ms", since(started));
			tracer.write(new AnalysisTracer.TraceRecord(userId, root, error));
		}
		catch (RuntimeException e) {
			log.warn("analysis_trace_failed stage=finish error={}", e.getClass().getSimpleName());
		}
	}

	// 제작자가 쓴 글(질의, context, 파서 출력)의 문자열 값에서 전화번호·이메일을 가린다. ID 키는 그대로 둔다.
	private static JsonNode masked(JsonNode node) {
		if (node == null) {
			return null;
		}
		JsonNode copy = node.deepCopy();
		maskInPlace(copy);
		return copy;
	}

	private static void maskInPlace(JsonNode node) {
		if (node instanceof ObjectNode object) {
			for (String key : List.copyOf(object.propertyNames())) {
				JsonNode value = object.get(key);
				if (ID_KEYS.contains(key)) {
					continue;
				}
				if (value.isString()) {
					object.put(key, ContactMasker.mask(value.asString()));
				}
				else {
					maskInPlace(value);
				}
			}
		}
		else if (node instanceof ArrayNode array) {
			for (int index = 0; index < array.size(); index++) {
				JsonNode value = array.get(index);
				if (value.isString()) {
					array.set(index, (JsonNode) JSON.valueToTree(ContactMasker.mask(value.asString())));
				}
				else {
					maskInPlace(value);
				}
			}
		}
	}

}

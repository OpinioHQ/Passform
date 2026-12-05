package com.opinio.passform.service.analysis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.opinio.passform.domain.analysis.ConditionMatch;
import com.opinio.passform.domain.analysis.EvaluationResult;
import com.opinio.passform.domain.analysis.MatchMode;
import com.opinio.passform.domain.analysis.ResponseRecord;
import com.opinio.passform.domain.error.DomainException;
import com.opinio.passform.domain.error.ErrorCode;
import com.opinio.passform.domain.form.Form;
import com.opinio.passform.domain.form.FormDefinition;
import com.opinio.passform.domain.form.FormVersion;
import com.opinio.passform.domain.form.FormVersionId;
import com.opinio.passform.domain.form.VersionQuestions;
import com.opinio.passform.domain.form.VersionQuestions.Question;
import com.opinio.passform.domain.response.Response;
import com.opinio.passform.llm.ConditionMatcher;
import com.opinio.passform.llm.QueryParser;
import com.opinio.passform.repository.FormRepository;
import com.opinio.passform.repository.FormVersionRepository;
import com.opinio.passform.repository.ResponseRepository;
import com.opinio.passform.service.analysis.AnalyzeView.ClarifyView;
import com.opinio.passform.service.analysis.AnalyzeView.CoverageView;
import com.opinio.passform.service.analysis.AnalyzeView.MatchedView;
import com.opinio.passform.service.analysis.AnalyzeView.ResultView;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// POST /forms/{form_id}/analyze (SPEC 5절 246·258~361행). 처리 순서는 코드가 고정한다(docs/api/analyze_api.md 2절).
// LLM을 부르는 동안 DB 연결을 잡지 않도록 메서드에 트랜잭션을 걸지 않는다. 읽는 값은 모두 즉시 로딩되는 열이다.
@Service
public class AnalysisService {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final FormRepository forms;

	private final FormVersionRepository formVersions;

	private final ResponseRepository responses;

	private final QueryParser parser;

	private final ConditionMatcher matcher;

	private final RequestContextSchema contextSchema;

	private final SummaryService summaries;

	private final PathAwareEvaluation pathAwareEvaluation = new PathAwareEvaluation();

	private AnalysisTracer tracer = AnalysisTracer.NONE;

	private AnalysisQuota quota = AnalysisQuota.NONE;

	public AnalysisService(FormRepository forms, FormVersionRepository formVersions, ResponseRepository responses,
			QueryParser parser, ConditionMatcher matcher, RequestContextSchema contextSchema, SummaryService summaries) {
		this.forms = forms;
		this.formVersions = formVersions;
		this.responses = responses;
		this.parser = parser;
		this.matcher = matcher;
		this.contextSchema = contextSchema;
		this.summaries = summaries;
	}

	// 추적 기록(ARCHITECTURE 8절). 저장소 없이 판정만 시험하는 테스트와 골든 실행기에서는 주입되지 않아 NONE이다.
	@Autowired(required = false)
	public void setTracer(AnalysisTracer tracer) {
		this.tracer = tracer;
	}

	// 체험 사용자의 하루 한도(SPEC 4절, AC96). 판정만 시험하는 테스트와 골든 실행기에서는 주입되지 않아 NONE이다.
	@Autowired(required = false)
	public void setQuota(AnalysisQuota quota) {
		this.quota = quota;
	}

	public AnalyzeView analyze(AnalyzeCommand command) {
		// 본문을 읽기 전에 소유를 확인한다. 형식 오류 때문에 403과 400이 뒤바뀌지 않는다.
		// 소유 확인 전에 끝나는 401·403·404는 분석을 하지 않은 요청이라 추적 기록을 남기지 않는다.
		Form form = requireOwnedForm(command.userId(), command.formId());
		AnalysisTrace trace = AnalysisTrace.start(tracer, command.userId(), form.getId());
		try {
			// 한도를 넘으면 본문을 읽지 않고 LLM도 부르지 않는다. 추적 기록에는 거절 코드만 남는다.
			quota.acquire(command.userId());
			AnalyzeView view = analyze(form, command.body(), trace);
			trace.output(view);
			return view;
		}
		catch (DomainException e) {
			trace.error(e.getErrorCode());
			throw e;
		}
		catch (RuntimeException e) {
			trace.error(ErrorCode.INTERNAL_ERROR);
			throw e;
		}
		finally {
			trace.finish();
		}
	}

	private AnalyzeView analyze(Form form, String body, AnalysisTrace trace) {
		trace.received(body);
		JsonNode request = readRequest(body);
		trace.input(request);
		// 통계 표현이 문항 문구·선택지인지 보려면 표 3행 전에 버전 정의가 필요하다. 판정은 하지 않고 읽기만 한다.
		Candidates candidates = candidates(form);
		List<VersionQuestions> versions = candidates.versions();

		String query = null;
		boolean statistics = false;
		boolean callsFormByName = false;
		RequestContext context;
		if (request.hasNonNull("query")) {
			query = request.get("query").asString();
			long scopeStarted = System.nanoTime();
			boolean asksVersionScope = QueryText.asksVersionScope(query);
			trace.scope(asksVersionScope, scopeStarted);
			if (asksVersionScope) {
				trace.clarifyAt("scope");
				return AnalyzeView.clarify(null, ClarifyRules.unsupportedScope());
			}
			long parseStarted = System.nanoTime();
			Optional<RequestContext> parsed = parse(query, trace);
			trace.parseDone(parseStarted);
			if (parsed.isEmpty()) {
				trace.clarifyAt("parse");
				return AnalyzeView.clarify(null, ClarifyRules.parseFailed());
			}
			statistics = QueryText.asksStatistics(query, versions);
			// 스키마 재검증 뒤, 표 3행 전에 보정한다(SPEC 346행). 조건이 있으면 선택지 문구를, 없으면 남는 낱말을 되살린다.
			// 파서가 문항 이름을 topic에 넣었으면 되살리기보다 먼저 target으로 옮긴다(SPEC 324행).
			// 추적 기록에 어느 보정이 값을 바꿨는지 적도록 단계마다 값을 남긴다. 순서와 입력은 한 식으로 쓰던 때와 같다.
			Map<String, RequestContext> steps = new LinkedHashMap<>();
			if (statistics) {
				context = parsed.get();
			}
			else {
				RequestContext toTarget = QueryText.topicToTarget(parsed.get(), versions);
				steps.put("topic_to_target", toTarget);
				RequestContext revivedOptions = QueryText.reviveDroppedOptions(query, toTarget, versions);
				steps.put("revive_dropped_options", revivedOptions);
				RequestContext revived = QueryText.reviveDroppedConditions(query, revivedOptions, versions);
				steps.put("revive_dropped_conditions", revived);
				context = liftTargetOption(query, parsed.get(), revived, versions);
				steps.put("lift_target_option", context);
				callsFormByName = QueryText.callsWholeResultByFormName(query, parsed.get(), context, versions, titles(candidates));
			}
			trace.correction(statistics, parsed.get(), steps, context);
		}
		else {
			context = RequestContextSchema.toContext(request.get("context"));
		}
		Evaluated evaluated = evaluate(form, query, statistics, context, callsFormByName, candidates, trace);
		return evaluated.clarify() != null ? evaluated.clarify() : result(evaluated, candidates, trace);
	}

	// 내보내기의 context 필터(AC49). analyze와 같은 되묻기·매칭·평가·정렬을 쓰고, 요약 경로는 부르지 않는다.
	// 행 순서: list는 분석의 response_ids 순서, 그 밖에는 저장소 순서(버전 → 제출 시각 → ID)다(SPEC 255행).
	public ExportSelection selectForExport(Form form, JsonNode context) {
		// context 내보내기도 LLM 매처를 부를 수 있어 같은 한도를 쓴다. 호출자가 소유를 확인했으므로 제작자가 요청자다.
		quota.acquire(form.getOwnerId());
		if (!contextSchema.errors(context).isEmpty()) {
			throw invalidContext();
		}
		Candidates candidates = candidates(form);
		Evaluated evaluated = evaluate(form, null, false, RequestContextSchema.toContext(context), false, candidates,
				AnalysisTrace.OFF);
		if (evaluated.clarify() != null) {
			return new ExportSelection(evaluated.clarify().clarify(), List.of());
		}
		Map<String, Response> byId = candidates.submitted()
			.stream()
			.collect(Collectors.toMap(response -> response.getId().toString(), response -> response));
		if (RequestContext.LIST.equals(evaluated.context().operation())) {
			return new ExportSelection(null, listOrder(evaluated).stream().map(byId::get).toList());
		}
		Set<String> matchedIds = Set.copyOf(evaluated.evaluation().responseIds());
		return new ExportSelection(null,
				candidates.submitted().stream().filter(r -> matchedIds.contains(r.getId().toString())).toList());
	}

	private Candidates candidates(Form form) {
		List<Response> submitted = responses.findSubmittedNotDeletedByFormId(form.getId());
		Map<Integer, Map<String, Object>> definitions = respondedDefinitions(form.getId(), submitted);
		List<VersionQuestions> versions = definitions.entrySet()
			.stream()
			.map(entry -> VersionQuestions.of(entry.getKey(), entry.getValue()))
			.toList();
		return new Candidates(submitted, definitions, versions);
	}

	// 응답이 남은 버전마다의 폼 제목. 제목이 없으면 빈 문자열이다.
	private static List<String> titles(Candidates candidates) {
		return candidates.definitions()
			.values()
			.stream()
			.map(definition -> definition.get("title") instanceof String title ? title : "")
			.toList();
	}

	// 표 3행부터 조건 평가까지다(analyze_api.md 2절). 되묻기면 clarify만 채워 돌려준다.
	// callsFormByName: 되살린 조건이 폼을 부르는 말이다({query}에만). 매처가 어느 버전에서도 연결하지 못하면 빼고 전체를 요약한다.
	private Evaluated evaluate(Form form, String query, boolean statistics, RequestContext requested,
			boolean callsFormByName, Candidates candidates, AnalysisTrace trace) {
		RequestContext context = requested.withoutUnusedKeys();
		List<VersionQuestions> versions = candidates.versions();
		Optional<ClarifyView> clarify = ClarifyRules.beforeMatching(query, context, aiSummaryEnabled(form), statistics,
				versions);
		if (clarify.isPresent()) {
			trace.clarifyAt("before_matching");
			return new Evaluated(AnalyzeView.clarify(context, clarify.get()), context, null, null);
		}

		Set<Integer> versionNumbers = versions.stream().map(VersionQuestions::formVersion).collect(Collectors.toSet());
		long matchStarted = System.nanoTime();
		List<ConditionMatch> matches = matcher.match(context.conditions(), versions)
			.stream()
			.filter(entry -> versionNumbers.contains(entry.formVersion()))
			.toList();
		trace.match(matches, versions, matchStarted);
		if (callsFormByName && matches.isEmpty()) {
			trace.droppedFormNames(context.conditions());
			context = context.withRevivedConditions(List.of());
		}

		List<ResponseRecord> records = candidates.submitted().stream().map(Response::toResponseRecord).toList();
		Map<Integer, FormDefinition> definitions = new TreeMap<>();
		candidates.definitions().forEach((version, definition) -> definitions.put(version, FormDefinition.from(definition)));
		ListSort sort = RequestContext.LIST.equals(context.operation()) && context.sort() != null
				? new ListSort(context.sort().by(), versions, definitions, records) : null;

		clarify = ClarifyRules.afterMatching(context, matches, versions, sort);
		if (clarify.isPresent()) {
			trace.clarifyAt("after_matching");
			return new Evaluated(AnalyzeView.clarify(context, clarify.get()), context, null, null);
		}
		MatchMode mode = context.match() == null ? null : MatchMode.valueOf(context.match().toUpperCase(Locale.ROOT));
		long evaluateStarted = System.nanoTime();
		EvaluationResult evaluation = pathAwareEvaluation.evaluate(context.conditions(), mode, matches, records, definitions);
		trace.evaluate(evaluation, evaluateStarted);
		return new Evaluated(null, context, evaluation, sort);
	}

	// 파서가 조건을 target에 섞은 꼴("홍보 지원자의 지원 동기")이면 그 선택지를 조건으로, 문항 문구를 target으로 고친다(SPEC 343행).
	// {query}에만 하고, 아래를 모두 만족할 때만 한다. 하나라도 어긋나면 고치지 않고 되묻기 표로 보낸다(AGENTS 3절 3·4항).
	// - 요약이다. 파서가 조건을 하나도 내지 않았고 match가 없거나 all이며, 보정 뒤에도 조건이 없다
	//   (부정·"또는" 조건과 섞여 뜻이 뒤집히는 경로를 막는다)
	// - target 안의 문항 문구가 하나이고, 남은 말이 그 문구보다 앞의 선택지 하나와 조사·일반어뿐이다
	// - 원문에 부정 표현이 없고, 그 선택지가 원문에 그대로 나오며, 원문에서 그 문항 문구와 선택지를 지우면
	//   조사·일반어·빈도 말·동작어만 남는다(그 폼의 선택지와 같은 낱말은 남은 말로 센다)
	//   (파서가 "미지원자"의 "미"처럼 원문의 말을 빼먹은 경우를 원문으로 확인한다)
	// target을 문항 문구로 고치므로 고친 context를 그대로 다시 보내도({context}) 같은 대상을 센다.
	private static RequestContext liftTargetOption(String query, RequestContext parsed, RequestContext corrected,
			List<VersionQuestions> versions) {
		boolean joinsWithAll = parsed.match() == null || "all".equals(parsed.match());
		if (!RequestContext.SUMMARIZE.equals(corrected.operation()) || !joinsWithAll || !parsed.conditions().isEmpty() || !corrected.conditions().isEmpty()) {
			return corrected;
		}
		Optional<TargetMatching.Lift> lift = TargetMatching.lift(corrected.target(), versions);
		if (lift.isEmpty() || lift.get().options().size() != 1 || !lift.get().optionsBeforeNote() || QueryText.hasNegation(query)) {
			return corrected;
		}
		String option = lift.get().options().get(0);
		// 파서가 원문에 없는 선택지를 target에 넣었으면("지원 동기 요약해줘" → target "홍보 지원자의 지원 동기") 고치지 않는다.
		if (QueryText.boundedSpans(query, option).isEmpty()) {
			return corrected;
		}
		if (!QueryText.residualWords(query, List.of(lift.get().note(), option), versions).isEmpty()) {
			return corrected;
		}
		return new RequestContext(List.of(option), parsed.match(), corrected.operation(), corrected.sort(), lift.get().note(),
				corrected.topic());
	}

	// 없거나 삭제된 폼은 404, 남의 폼은 403이다.
	public Form requireOwnedForm(UUID userId, String formId) {
		Form form = parseFormId(formId).flatMap(forms::findById)
			.filter(found -> found.getDeletedAt() == null)
			.orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND));
		if (!form.getOwnerId().equals(userId)) {
			throw new DomainException(ErrorCode.FORBIDDEN);
		}
		return form;
	}

	private static Optional<UUID> parseFormId(String formId) {
		try {
			return Optional.of(UUID.fromString(formId));
		}
		catch (IllegalArgumentException e) {
			return Optional.empty();
		}
	}

	// 질문 글자 수 상한(F28). 화면 입력칸 maxLength와 같은 단위(String.length())로, 받은 문자열 그대로 잰다.
	// 넘으면 빈 질문과 같은 invalid_context이고 파서를 부르지 않는다.
	static final int MAX_QUERY_CHARS = 500;

	// {query}와 {context} 중 정확히 하나만 받는다(SPEC 246행). context는 스키마까지 검사한다(AC32).
	private JsonNode readRequest(String body) {
		JsonNode request = readJson(body).orElseThrow(AnalysisService::invalidContext);
		if (!request.isObject()) {
			throw invalidContext();
		}
		for (String key : request.propertyNames()) {
			if (!"query".equals(key) && !"context".equals(key)) {
				throw invalidContext();
			}
		}
		boolean hasQuery = request.hasNonNull("query");
		boolean hasContext = request.hasNonNull("context");
		if (hasQuery == hasContext) {
			throw invalidContext();
		}
		if (hasQuery && (!request.get("query").isString() || request.get("query").asString().isBlank()
				|| request.get("query").asString().length() > MAX_QUERY_CHARS)) {
			throw invalidContext();
		}
		if (hasContext && !contextSchema.errors(request.get("context")).isEmpty()) {
			throw invalidContext();
		}
		return request;
	}

	// 형식 오류에만 1회 다시 부른다(AC30). operation null은 스키마에 맞으므로 여기서 걸리지 않는다.
	private Optional<RequestContext> parse(String query, AnalysisTrace trace) {
		String previousError = null;
		for (int attempt = 0; attempt < 2; attempt++) {
			String output = parser.parse(query, previousError);
			Optional<JsonNode> json = readJson(output);
			List<String> errors = json.isEmpty() ? List.of("JSON 객체가 아니다") : contextSchema.errors(json.get());
			trace.parseAttempt(json.orElse(null), errors);
			if (errors.isEmpty()) {
				return json.map(RequestContextSchema::toContext);
			}
			previousError = String.join("; ", errors);
		}
		return Optional.empty();
	}

	private static Optional<JsonNode> readJson(String text) {
		if (text == null || text.isBlank()) {
			return Optional.empty();
		}
		try {
			return Optional.of(JSON.readTree(text));
		}
		catch (JacksonException e) {
			return Optional.empty();
		}
	}

	private static DomainException invalidContext() {
		return new DomainException(ErrorCode.INVALID_CONTEXT);
	}

	// 첫 배포 뒤 잠기므로 최신 배포 정의에서 읽고, 배포 전이면 작업 정의에서 읽는다. 없으면 꺼짐이다(SPEC 167행).
	private boolean aiSummaryEnabled(Form form) {
		Map<String, Object> definition = form.getDefinitionVersion() == null ? form.getWorkingDefinition()
				: versionDefinition(form.getId(), form.getDefinitionVersion()).getDefinition();
		return definition != null && definition.get("settings") instanceof Map<?, ?> settings
				&& settings.get("ai_summary") instanceof Map<?, ?> aiSummary && Boolean.TRUE.equals(aiSummary.get("enabled"));
	}

	// 제출 응답이 있는 버전의 배포 정의. 버전 오름차순이다.
	private Map<Integer, Map<String, Object>> respondedDefinitions(UUID formId, List<Response> submitted) {
		Map<Integer, Map<String, Object>> definitions = new TreeMap<>();
		submitted.stream()
			.map(Response::getFormVersion)
			.distinct()
			.forEach(version -> definitions.put(version, versionDefinition(formId, version).getDefinition()));
		return definitions;
	}

	private FormVersion versionDefinition(UUID formId, int version) {
		return formVersions.findById(new FormVersionId(formId, version))
			.orElseThrow(() -> new IllegalStateException("배포 정의가 없다: 폼 버전 " + version));
	}

	// 결과 처리(analyze_api.md 2절 ⑤·⑥). sort는 list에 sort가 있을 때만 있다.
	private AnalyzeView result(Evaluated evaluated, Candidates candidates, AnalysisTrace trace) {
		RequestContext context = evaluated.context();
		EvaluationResult evaluation = evaluated.evaluation();
		List<VersionQuestions> versions = candidates.versions();
		if (RequestContext.SUMMARIZE.equals(context.operation())) {
			return summaryResult(context, versions, candidates.submitted(), evaluation, trace);
		}
		List<String> responseIds = null;
		List<Integer> sortUnavailable = null;
		if (RequestContext.LIST.equals(context.operation())) {
			responseIds = listOrder(evaluated);
			if (evaluated.sort() != null) {
				sortUnavailable = evaluated.sort().unavailableVersions(evaluation.responseIds());
			}
		}
		return AnalyzeView.ok(context, matchedViews(evaluation.matched(), versions),
				CoverageView.of(evaluation.coverage(), sortUnavailable),
				new ResultView(context.operation(), evaluation.count(), responseIds, null));
	}

	// list의 response_ids 순서다. analyze 출력과 내보내기 행이 같은 순서를 쓴다(AC49).
	private static List<String> listOrder(Evaluated evaluated) {
		List<String> responseIds = evaluated.evaluation().responseIds();
		if (evaluated.sort() == null) {
			return responseIds;
		}
		RequestContext.Sort sort = evaluated.context().sort();
		return evaluated.sort().sort(responseIds, sort.order() == null ? "asc" : sort.order());
	}

	// 요약 대상은 조건 평가가 정한 일치 응답이고, 위에서 한 번 읽은 응답에서 고른다(AC20, AC88).
	private AnalyzeView summaryResult(RequestContext context, List<VersionQuestions> versions, List<Response> submitted,
			EvaluationResult evaluation, AnalysisTrace trace) {
		Set<String> matchedIds = Set.copyOf(evaluation.responseIds());
		List<Response> matched = submitted.stream()
			.filter(response -> matchedIds.contains(response.getId().toString()))
			.sorted(Comparator.comparing(response -> response.getId().toString()))
			.toList();
		long summaryStarted = System.nanoTime();
		SummaryService.Outcome outcome = summaries.summarize(context, versions, matched);
		trace.summary(outcome, summaryStarted);
		return AnalyzeView.ok(context, matchedViews(evaluation.matched(), versions),
				CoverageView.of(evaluation.coverage().withSummaryUnavailable(outcome.unavailableVersions()), null),
				new ResultView(context.operation(), evaluation.count(), evaluation.responseIds(), outcome.summary()));
	}

	private static List<MatchedView> matchedViews(List<ConditionMatch> matched, List<VersionQuestions> versions) {
		Map<Integer, Map<String, Question>> lookup = ClarifyRules.lookup(versions);
		List<MatchedView> views = new ArrayList<>();
		for (ConditionMatch entry : matched) {
			Question question = ClarifyRules.question(lookup, entry.formVersion(), entry.questionId());
			views.add(new MatchedView(entry.condition(), entry.formVersion(), entry.questionId(), question.questionNote(),
					entry.kind().name().toLowerCase(Locale.ROOT), entry.option()));
		}
		return List.copyOf(views);
	}

	public record AnalyzeCommand(UUID userId, String formId, String body) {
	}

	// clarify가 있으면 파일을 만들지 않는다. responses는 내보낼 행 순서다.
	public record ExportSelection(ClarifyView clarify, List<Response> responses) {
	}

	private record Candidates(List<Response> submitted, Map<Integer, Map<String, Object>> definitions,
			List<VersionQuestions> versions) {
	}

	// clarify가 있으면 evaluation과 sort는 null이다. sort는 list에 sort가 있을 때만 있다.
	private record Evaluated(AnalyzeView clarify, RequestContext context, EvaluationResult evaluation, ListSort sort) {
	}

}

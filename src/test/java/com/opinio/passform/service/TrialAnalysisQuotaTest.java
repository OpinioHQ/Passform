package com.opinio.passform.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.opinio.passform.domain.error.DomainException;
import com.opinio.passform.domain.error.ErrorCode;
import com.opinio.passform.domain.form.Form;
import com.opinio.passform.domain.form.FormVersion;
import com.opinio.passform.domain.form.FormVersionId;
import com.opinio.passform.domain.response.Response;
import com.opinio.passform.llm.ConditionMatcher;
import com.opinio.passform.llm.QueryParser;
import com.opinio.passform.repository.FormRepository;
import com.opinio.passform.repository.FormVersionRepository;
import com.opinio.passform.repository.ResponseRepository;
import com.opinio.passform.service.analysis.AnalysisService;
import com.opinio.passform.service.analysis.AnalysisService.AnalyzeCommand;
import com.opinio.passform.service.analysis.RequestContextSchema;
import com.opinio.passform.service.analysis.SummaryService;
import com.opinio.passform.support.GuardContextTest.MovableClock;
import com.opinio.passform.support.TestData;

import tools.jackson.databind.json.JsonMapper;

// 체험 사용자의 AI 결과 탐색 하루 한도(SPEC 4절, AC96): 사용자당 10회, 체험 사용자 전체 300회, Asia/Seoul 날짜로 초기화.
// 넘으면 파서(LLM)를 부르지 않고 409 trial_limit_reached(reason analysis)다. 시계는 앞으로 돌릴 수 있는 고정 시계다.
class TrialAnalysisQuotaTest {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	// 설정 기본값(application.properties, SPEC 4절)과 같은 값이다.
	private static final int PER_USER = 10;

	private static final int TOTAL = 300;

	private final Set<UUID> trialUsers = new HashSet<>();

	private final TrialRules rules = new TrialRules() {

		@Override
		public boolean isTrialUser(UUID userId) {
			return trialUsers.contains(userId);
		}

	};

	private final MovableClock clock = new MovableClock();

	private final TrialAnalysisQuota quota = new TrialAnalysisQuota(rules, clock, PER_USER, TOTAL);

	private final QueryParser parser = mock(QueryParser.class);

	private UUID trialUser() {
		UUID id = UUID.randomUUID();
		trialUsers.add(id);
		return id;
	}

	// 사용자 한 명이 소유한 폼 하나와 응답 한 건. 파서는 건수 세기 요청을 돌려준다.
	private AnalysisService serviceFor(UUID owner, UUID formId) {
		Map<String, Object> definition = Map.of("settings", Map.of("ai_summary", Map.of("enabled", false)), "sections",
				List.of(Map.of("section_id", "s1", "questions", List.of(Map.of("question_id", "q1", "question_note", "학과",
						"question_type", "dropdown", "options", List.of("소프트웨어학과", "경영학과"))))));
		FormVersionRepository versions = mock(FormVersionRepository.class);
		when(versions.findById(new FormVersionId(formId, 1)))
			.thenReturn(Optional.of(new FormVersion(formId, 1, definition, Instant.EPOCH)));
		Response response = TestData.submitted(formId, null, 1, TestData.NOW);
		ReflectionTestUtils.setField(response, "id", UUID.randomUUID());
		Form form = new Form(owner, definition, Instant.EPOCH);
		ReflectionTestUtils.setField(form, "id", formId);
		ReflectionTestUtils.setField(form, "definitionVersion", 1);
		FormRepository forms = mock(FormRepository.class);
		when(forms.findById(formId)).thenReturn(Optional.of(form));
		ResponseRepository responses = mock(ResponseRepository.class);
		when(responses.findSubmittedNotDeletedByFormId(formId)).thenReturn(List.of(response));
		ConditionMatcher matcher = mock(ConditionMatcher.class);
		when(matcher.match(anyList(), anyList())).thenReturn(List.of());
		when(parser.parse(anyString(), nullable(String.class))).thenReturn("{\"conditions\":[],\"operation\":\"count\"}");
		AnalysisService service = new AnalysisService(forms, versions, responses, parser, matcher,
				new RequestContextSchema(), mock(SummaryService.class));
		service.setQuota(quota);
		return service;
	}

	private static AnalyzeCommand ask(UUID owner, UUID formId) {
		return new AnalyzeCommand(owner, formId.toString(), JSON.writeValueAsString(Map.of("query", "전체 응답 몇 건?")));
	}

	private static void assertAnalysisLimit(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
		assertThatThrownBy(call).isInstanceOf(DomainException.class).satisfies(thrown -> {
			DomainException e = (DomainException) thrown;
			assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TRIAL_LIMIT_REACHED);
			assertThat(e.getDetails()).containsEntry("reason", "analysis");
		});
	}

	@Test
	void 체험_사용자의_11번째_요청은_파서를_부르지_않고_거절한다() {
		UUID owner = trialUser();
		UUID formId = UUID.randomUUID();
		AnalysisService service = serviceFor(owner, formId);

		for (int i = 0; i < PER_USER; i++) {
			assertThat(service.analyze(ask(owner, formId)).status()).isIn("ok", "clarify");
		}
		assertAnalysisLimit(() -> service.analyze(ask(owner, formId)));

		verify(parser, times(PER_USER)).parse(anyString(), nullable(String.class));
	}

	@Test
	void 체험_사용자_전체_301번째_요청은_다른_사용자라도_거절한다() {
		for (int user = 0; user < TOTAL / PER_USER; user++) {
			UUID id = trialUser();
			for (int i = 0; i < PER_USER; i++) {
				quota.acquire(id);
			}
		}
		UUID fresh = trialUser();
		UUID formId = UUID.randomUUID();
		AnalysisService service = serviceFor(fresh, formId);

		assertAnalysisLimit(() -> service.analyze(ask(fresh, formId)));
		verify(parser, never()).parse(anyString(), nullable(String.class));
	}

	// 검토(PR #207): 전체 한도 경계. 299회까지 쓴 뒤 새 사용자의 300번째는 받고, 또 다른 새 사용자의 301번째는 거절한다.
	@Test
	void 체험_사용자_전체_300번째는_받고_301번째는_거절한다() {
		for (int user = 0; user < TOTAL / PER_USER - 1; user++) {
			UUID id = trialUser();
			for (int i = 0; i < PER_USER; i++) {
				quota.acquire(id);
			}
		}
		UUID almost = trialUser();
		for (int i = 0; i < PER_USER - 1; i++) {
			quota.acquire(almost);
		}

		quota.acquire(trialUser());
		assertAnalysisLimit(() -> quota.acquire(trialUser()));
		assertAnalysisLimit(() -> quota.acquire(almost));
	}

	@Test
	void 설정한_한도_값을_쓴다() {
		TrialAnalysisQuota small = new TrialAnalysisQuota(rules, clock, 1, 3);
		UUID first = trialUser();
		small.acquire(first);
		assertAnalysisLimit(() -> small.acquire(first));
		small.acquire(trialUser());
		small.acquire(trialUser());
		assertAnalysisLimit(() -> small.acquire(trialUser()));
	}

	@Test
	void 서울_날짜가_바뀌면_다시_센다() {
		// 2026-11-05T14:59:59Z는 서울 23:59:59다. 1초 뒤 서울 날짜가 바뀐다.
		clock.advance(Duration.between(TestData.NOW, Instant.parse("2026-11-05T14:59:59Z")));
		UUID owner = trialUser();
		for (int i = 0; i < PER_USER; i++) {
			quota.acquire(owner);
		}
		assertAnalysisLimit(() -> quota.acquire(owner));

		clock.advance(Duration.ofSeconds(1));

		quota.acquire(owner);
	}

	@Test
	void Google_사용자는_세지_않는다() {
		UUID owner = UUID.randomUUID();
		UUID formId = UUID.randomUUID();
		AnalysisService service = serviceFor(owner, formId);

		for (int i = 0; i < PER_USER + 5; i++) {
			service.analyze(ask(owner, formId));
		}
		verify(parser, times(PER_USER + 5)).parse(anyString(), nullable(String.class));
	}

	@Test
	void context_내보내기도_같은_한도를_쓴다() {
		UUID owner = trialUser();
		UUID formId = UUID.randomUUID();
		AnalysisService service = serviceFor(owner, formId);
		Form form = service.requireOwnedForm(owner, formId.toString());
		for (int i = 0; i < PER_USER; i++) {
			service.selectForExport(form, JSON.readTree("{\"conditions\":[],\"operation\":\"list\"}"));
		}

		assertAnalysisLimit(() -> service.analyze(ask(owner, formId)));
	}

}

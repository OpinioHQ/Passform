package com.opinio.passform.service;

import static com.opinio.passform.support.FormDefinitions.definition;
import static com.opinio.passform.support.FormDefinitions.section;
import static com.opinio.passform.support.FormDefinitions.text;
import static com.opinio.passform.support.TestData.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.opinio.passform.domain.form.Form;
import com.opinio.passform.domain.form.FormStatus;
import com.opinio.passform.domain.form.FormVersion;
import com.opinio.passform.repository.FormRepository;
import com.opinio.passform.repository.FormVersionRepository;
import com.opinio.passform.repository.ResponseRepository;
import com.opinio.passform.repository.UserRepository;
import com.opinio.passform.support.DatabaseTest;
import com.opinio.passform.support.TestData;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;

// #183: 같은 제작자의 제출은 DB 연결 없이 메모리 줄에서 기다리고, 그동안 조회는 연결을 얻는다. 선착순 인원(AC85)은 그대로다.
// 실제 Postgres에서 커밋해 보므로 @Transactional을 붙이지 않는다.
class SubmitQueueDatabaseTest extends DatabaseTest {

	// Hikari 기본 최대 연결 10개보다 많다. 기다리는 제출이 연결을 쥐면 조회가 연결 시간 제한(시험 3초)에 걸린다.
	private static final int WAITERS = 12;

	private static final String ANSWER = "{\"form_version\":1,\"answers\":[{\"question_id\":\"q1\",\"value\":\"값\"}],"
			+ "\"consent_agreed\":true}";

	@Autowired
	private WebApplicationContext context;

	@Autowired
	private SubmitQueue queue;

	@Autowired
	private DataSource dataSource;

	@Autowired
	private UserRepository users;

	@Autowired
	private FormRepository forms;

	@Autowired
	private FormVersionRepository versions;

	@Autowired
	private ResponseRepository responses;

	@Autowired
	private JdbcTemplate jdbc;

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
	}

	// 커밋을 보는 테스트라 행이 남는다. DB 전체 행 수를 세는 다른 테스트에 영향을 주지 않게 지운다.
	@AfterEach
	void removeCommittedRows() {
		jdbc.update("delete from responses");
	}

	@Test
	void 같은_제작자의_제출이_줄에서_기다리는_동안_DB_연결을_쥐지_않고_조회는_막히지_않는다() throws Exception {
		UUID ownerId = users.saveAndFlush(TestData.newUser()).getId();
		UUID formId = openForm(ownerId, null);
		String slug = "queue-" + formId;
		jdbc.update("update forms set slug = ? where form_id = ?", slug, formId);
		HikariPoolMXBean pool = dataSource.unwrap(HikariDataSource.class).getHikariPoolMXBean();
		ExecutorService threads = Executors.newFixedThreadPool(WAITERS);
		try {
			List<Future<MockHttpServletResponse>> submits = new ArrayList<>();
			// 시험 스레드가 그 제작자의 줄을 먼저 잡아 제출들이 줄에서 기다리게 한다.
			MockHttpServletResponse view = queue.inLine(ownerId, formId, () -> {
				for (int i = 0; i < WAITERS; i++) {
					submits.add(threads.submit(() -> submit(formId)));
				}
				await(() -> queue.waiting(ownerId) == WAITERS, "제출 12건이 줄에서 기다린다");
				await(() -> pool.getActiveConnections() == 0, "기다리는 제출은 DB 연결을 쥐지 않는다");
				assertThat(pool.getThreadsAwaitingConnection()).isZero();
				return call(() -> mockMvc.perform(get("/f/" + slug)).andReturn().getResponse());
			});

			assertThat(view.getStatus()).isEqualTo(200);
			for (Future<MockHttpServletResponse> submit : submits) {
				assertThat(submit.get(60, TimeUnit.SECONDS).getStatus()).isEqualTo(201);
			}
			assertThat(responses.countSubmittedNotDeleted(formId)).isEqualTo(WAITERS);
			assertThat(queue.lineCount()).isZero();
		}
		finally {
			threads.shutdownNow();
		}
	}

	// 같은 제작자의 두 폼에 동시에 제출해도 폼마다 남은 자리 1에 한 건만 저장된다(AC85). 줄은 제작자 단위다.
	@Test
	void 같은_제작자의_두_폼에_동시에_제출해도_폼마다_인원을_넘지_않는다() throws Exception {
		int limit = 3;
		int perForm = 6;
		UUID ownerId = users.saveAndFlush(TestData.newUser()).getId();
		ExecutorService threads = Executors.newFixedThreadPool(perForm * 2);
		try {
			for (int round = 0; round < 5; round++) {
				UUID first = openForm(ownerId, limit);
				UUID second = openForm(ownerId, limit);
				for (UUID formId : List.of(first, second)) {
					for (int i = 0; i < limit - 1; i++) {
						responses.saveAndFlush(TestData.submitted(formId, null, 1, NOW));
					}
				}

				CountDownLatch start = new CountDownLatch(1);
				List<Future<MockHttpServletResponse>> firstResults = new ArrayList<>();
				List<Future<MockHttpServletResponse>> secondResults = new ArrayList<>();
				for (int i = 0; i < perForm; i++) {
					firstResults.add(threads.submit(afterStart(start, first)));
					secondResults.add(threads.submit(afterStart(start, second)));
				}
				start.countDown();

				for (List<Future<MockHttpServletResponse>> results : List.of(firstResults, secondResults)) {
					List<Integer> statuses = new ArrayList<>();
					for (Future<MockHttpServletResponse> result : results) {
						MockHttpServletResponse response = result.get(60, TimeUnit.SECONDS);
						statuses.add(response.getStatus());
						if (response.getStatus() != 201) {
							assertThat(response.getContentAsString()).isEqualTo("{\"error\":\"form_closed\"}");
						}
					}
					assertThat(statuses).as("라운드 %d", round).containsOnlyOnce(201).containsOnly(201, 409);
				}
				for (UUID formId : List.of(first, second)) {
					assertThat(responses.countSubmittedNotDeleted(formId)).as("라운드 %d", round).isEqualTo(limit);
					assertThat(forms.findById(formId).orElseThrow().getStatus()).isEqualTo(FormStatus.CLOSED);
				}
			}
			assertThat(queue.lineCount()).isZero();
		}
		finally {
			threads.shutdownNow();
		}
	}

	private UUID openForm(UUID ownerId, Integer limit) {
		Map<String, Object> definition = new LinkedHashMap<>(
				definition("one_question", List.of(section("s1", text("q1", true)))));
		definition.put("consent_template_id", "consent_default");
		UUID formId = forms.saveAndFlush(new Form(ownerId, definition, NOW)).getId();
		versions.saveAndFlush(new FormVersion(formId, 1, definition, NOW));
		jdbc.update("update forms set status = 'OPEN', definition_version = 1, response_limit = ? where form_id = ?", limit,
				formId);
		return formId;
	}

	private Callable<MockHttpServletResponse> afterStart(CountDownLatch start, UUID formId) {
		return () -> {
			assertThat(start.await(10, TimeUnit.SECONDS)).isTrue();
			return submit(formId);
		};
	}

	private MockHttpServletResponse submit(UUID formId) throws Exception {
		return mockMvc
			.perform(post("/forms/" + formId + "/responses").with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content(ANSWER))
			.andReturn()
			.getResponse();
	}

	private static void await(BooleanSupplier condition, String description) {
		long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
		while (!condition.getAsBoolean()) {
			if (System.nanoTime() > until) {
				throw new AssertionError("시간 안에 성립하지 않았다: " + description);
			}
			Thread.onSpinWait();
		}
	}

	private static <T> T call(Callable<T> action) {
		try {
			return action.call();
		}
		catch (Exception exception) {
			throw new IllegalStateException(exception);
		}
	}

}

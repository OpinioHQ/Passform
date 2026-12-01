package com.opinio.passform.llm;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.opinio.passform.domain.error.DomainException;
import com.opinio.passform.domain.error.ErrorCode;

import tools.jackson.databind.JsonNode;

// 요약의 OpenAI 호출(AGENTS 7절). 키는 OS 환경변수로만 읽고 없어도 앱은 뜬다.
// 로그에는 용도, 모델, 소요 시간, 토큰만 남긴다. 키, 응답 원문, 요청 본문은 남기지 않는다.
@Component
public class OpenAiClient implements LlmClient, EmbeddingClient {

	private static final Logger log = LoggerFactory.getLogger(OpenAiClient.class);

	static final String EMBEDDING_MODEL = "text-embedding-3-small";

	private static final int EMBEDDING_BATCH = 256;

	private static final String EMBEDDINGS = "/embeddings";

	private final RestClient rest;

	private final String apiKey;

	public OpenAiClient() {
		this(System.getenv("OPENAI_API_KEY"), "https://api.openai.com/v1");
	}

	OpenAiClient(String apiKey, String baseUrl) {
		this.apiKey = apiKey;
		JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(
				HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
		requests.setReadTimeout(Duration.ofSeconds(60));
		this.rest = RestClient.builder().baseUrl(baseUrl).requestFactory(requests).build();
	}

	@Override
	public String respond(LlmRequest request) {
		return outputText(post("/responses", responseBody(request), request.purpose(), request.model()));
	}

	@Override
	public List<double[]> embed(String purpose, List<String> texts) {
		List<double[]> vectors = new ArrayList<>();
		for (int start = 0; start < texts.size(); start += EMBEDDING_BATCH) {
			List<String> batch = texts.subList(start, Math.min(start + EMBEDDING_BATCH, texts.size()));
			Map<String, Object> body = new LinkedHashMap<>();
			body.put("model", EMBEDDING_MODEL);
			body.put("input", batch);
			body.put("encoding_format", "float");
			vectors.addAll(vectorsOf(post(EMBEDDINGS, body, purpose, EMBEDDING_MODEL), batch.size()));
		}
		return vectors;
	}

	private JsonNode post(String path, Map<String, Object> body, String purpose, String model) {
		if (apiKey == null || apiKey.isBlank()) {
			LlmCallLog.report(new LlmCallLog.Call(purpose, model, 0, null, null, null, NOT_CONFIGURED));
			throw new DomainException(ErrorCode.LLM_UNAVAILABLE);
		}
		long started = System.nanoTime();
		try {
			JsonNode response = rest.post()
				.uri(path)
				.header("Authorization", "Bearer " + apiKey)
				.contentType(MediaType.APPLICATION_JSON)
				.body(body)
				.retrieve()
				.body(JsonNode.class);
			long elapsed = (System.nanoTime() - started) / 1_000_000;
			if (response == null) {
				LlmCallLog.report(new LlmCallLog.Call(purpose, model, elapsed, null, null, null, EMPTY_RESPONSE));
				throw new DomainException(ErrorCode.LLM_UNAVAILABLE);
			}
			Usage usage = Usage.of(response.path("usage"), EMBEDDINGS.equals(path));
			if (incompleteReason(response) != null) {
				reportIncomplete(log, purpose, model, elapsed, usage, incompleteReason(response));
				throw new DomainException(ErrorCode.LLM_UNAVAILABLE);
			}
			log.info("llm_call purpose={} model={} elapsed_ms={} input_tokens={} output_tokens={} total_tokens={}", purpose,
					model, elapsed, Usage.forLog(usage.input()), Usage.forLog(usage.output()), Usage.forLog(usage.total()));
			LlmCallLog.report(new LlmCallLog.Call(purpose, model, elapsed, usage.input(), usage.output(), usage.total(), null));
			return response;
		}
		catch (RestClientException e) {
			long elapsed = (System.nanoTime() - started) / 1_000_000;
			log.warn("llm_call_failed purpose={} model={} elapsed_ms={} error={}", purpose, model, elapsed,
					e.getClass().getSimpleName());
			LlmCallLog.report(
					new LlmCallLog.Call(purpose, model, elapsed, null, null, null, e.getClass().getSimpleName()));
			throw new DomainException(ErrorCode.LLM_UNAVAILABLE);
		}
	}

	// 키가 없어 부르지 못한 호출과 본문 없는 응답의 error 값이다. 그 밖의 실패는 예외 클래스 이름이다.
	static final String NOT_CONFIGURED = "not_configured";

	static final String EMPTY_RESPONSE = "empty_response";

	// 출력 상한(max_output_tokens) 등으로 응답이 끝나지 못한 호출의 error 값이다. 부분 출력은 쓰지 않는다.
	static final String INCOMPLETE = "incomplete";

	// Responses API의 status가 incomplete면 incomplete_details.reason을 돌려준다. 아니면 null이다.
	// 이유는 소문자·밑줄 낱말일 때만 그대로 두고, 그 밖의 값은 unknown으로 남긴다(응답 본문을 로그에 옮기지 않는다).
	static String incompleteReason(JsonNode response) {
		if (!INCOMPLETE.equals(response.path("status").asString(""))) {
			return null;
		}
		String reason = response.path("incomplete_details").path("reason").asString("");
		return reason.matches("[a-z_]{1,40}") ? reason : "unknown";
	}

	static void reportIncomplete(Logger log, String purpose, String model, long elapsed, Usage usage, String reason) {
		log.warn("llm_call_failed purpose={} model={} elapsed_ms={} error={} reason={} input_tokens={} output_tokens={} total_tokens={}",
				purpose, model, elapsed, INCOMPLETE, reason, Usage.forLog(usage.input()), Usage.forLog(usage.output()),
				Usage.forLog(usage.total()));
		LlmCallLog.report(new LlmCallLog.Call(purpose, model, elapsed, usage.input(), usage.output(), usage.total(), INCOMPLETE));
	}

	// Responses API는 input_tokens·output_tokens·total_tokens, 임베딩 API는 prompt_tokens·total_tokens를 준다.
	// 임베딩은 출력 토큰이 없으므로 0으로 둔다. 응답에 없는 값은 null이고 로그에는 -1로 찍는다.
	record Usage(Integer input, Integer output, Integer total) {

		static Usage of(JsonNode usage, boolean embedding) {
			Integer input = embedding ? intOrNull(usage, "prompt_tokens") : intOrNull(usage, "input_tokens");
			Integer output = embedding ? Integer.valueOf(0) : intOrNull(usage, "output_tokens");
			return new Usage(input, output, intOrNull(usage, "total_tokens"));
		}

		private static Integer intOrNull(JsonNode usage, String field) {
			JsonNode value = usage.path(field);
			return value.isNumber() ? Integer.valueOf(value.asInt()) : null;
		}

		static int forLog(Integer value) {
			return value == null ? -1 : value;
		}

	}

	private static Map<String, Object> responseBody(LlmRequest request) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("model", request.model());
		body.put("instructions", request.instructions());
		body.put("input", request.input());
		body.put("reasoning", Map.of("effort", "none"));
		if (request.temperature() != null) {
			body.put("temperature", request.temperature());
		}
		if (request.maxOutputTokens() != null) {
			body.put("max_output_tokens", request.maxOutputTokens());
		}
		body.put("text", Map.of("format",
				Map.of("type", "json_schema", "name", request.schemaName(), "schema", request.schema(), "strict", true)));
		body.put("store", false);
		return body;
	}

	// 출력 상한 등으로 잘린 응답(status incomplete)은 여기 오기 전에 503으로 끝난다(post).
	// 거절처럼 output_text가 없는 응답은 빈 문자열로 돌아가 호출하는 쪽의 형식 검사를 탄다.
	private static String outputText(JsonNode response) {
		StringBuilder text = new StringBuilder();
		for (JsonNode item : response.path("output")) {
			if ("message".equals(item.path("type").asString(""))) {
				for (JsonNode content : item.path("content")) {
					if ("output_text".equals(content.path("type").asString(""))) {
						text.append(content.path("text").asString(""));
					}
				}
			}
		}
		return text.toString();
	}

	private static List<double[]> vectorsOf(JsonNode response, int expected) {
		double[][] vectors = new double[expected][];
		for (JsonNode item : response.path("data")) {
			int index = item.path("index").asInt(-1);
			if (index < 0 || index >= expected) {
				throw new DomainException(ErrorCode.LLM_UNAVAILABLE);
			}
			JsonNode embedding = item.path("embedding");
			double[] vector = new double[embedding.size()];
			for (int position = 0; position < vector.length; position++) {
				vector[position] = embedding.get(position).asDouble();
			}
			vectors[index] = vector;
		}
		for (double[] vector : vectors) {
			if (vector == null || vector.length == 0) {
				throw new DomainException(ErrorCode.LLM_UNAVAILABLE);
			}
		}
		return List.of(vectors);
	}

}

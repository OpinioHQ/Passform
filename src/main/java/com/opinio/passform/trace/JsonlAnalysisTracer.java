package com.opinio.passform.trace;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.opinio.passform.service.analysis.AnalysisTracer;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

// 분석 요청마다 JSON Lines 한 줄을 이어 쓴다(ARCHITECTURE 8절, #182). 기본은 꺼짐이라 시험·CI는 파일을 만들지 않는다.
// 로컬은 저장소의 logs/trace.jsonl, 운영 서버는 Docker 볼륨 안의 파일에 쓴다(deploy/compose.yml).
// 사용자는 서버 비밀값으로 만든 HMAC-SHA256 가명 키로만 남긴다. 비밀값이 없으면 null이다.
// 쓰기에 실패하면 경고 한 줄(경로·예외 클래스)만 남기고 분석 응답은 그대로 둔다.
@Component
public class JsonlAnalysisTracer implements AnalysisTracer {

	private static final Logger log = LoggerFactory.getLogger(JsonlAnalysisTracer.class);

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private static final int PSEUDONYM_HEX_CHARS = 12;

	private final boolean enabled;

	private final Path path;

	private final String pseudonymKey;

	private final Clock clock;

	private final TraceVersions versions;

	@Autowired
	public JsonlAnalysisTracer(@Value("${passform.trace.enabled:false}") boolean enabled,
			@Value("${passform.trace.path:logs/trace.jsonl}") String path,
			@Value("${passform.trace.pseudonym-key:}") String pseudonymKey,
			@Value("${passform.trace.commit:}") String commit, Clock clock) {
		this(enabled, Path.of(path), pseudonymKey, clock, enabled ? TraceVersions.load(commit) : null);
	}

	JsonlAnalysisTracer(boolean enabled, Path path, String pseudonymKey, Clock clock, TraceVersions versions) {
		this.enabled = enabled;
		this.path = path;
		this.pseudonymKey = pseudonymKey == null || pseudonymKey.isBlank() ? null : pseudonymKey;
		this.clock = clock;
		this.versions = versions;
	}

	@Override
	public boolean enabled() {
		return enabled;
	}

	@Override
	public Instant now() {
		return clock.instant();
	}

	@Override
	public void write(TraceRecord record) {
		if (!enabled) {
			return;
		}
		try {
			ObjectNode body = record.body();
			body.put("user", pseudonym(record.userId()));
			body.set("versions", versions.toNode(JSON));
			if (record.error() == null) {
				body.putNull("error");
			}
			else {
				// 오류 코드만 남긴다. HTTP 상태 매핑은 advice에만 있다(AGENTS 5절).
				body.putObject("error").put("code", record.error().code());
			}
			append((JSON.writeValueAsString(body) + "\n").getBytes(StandardCharsets.UTF_8));
		}
		catch (IOException | RuntimeException e) {
			log.warn("analysis_trace_write_failed path={} error={}", path, e.getClass().getSimpleName());
		}
	}

	// 한 줄을 한 번에 이어 쓴다. 같은 프로세스의 동시 요청은 이 잠금으로 줄이 섞이지 않는다.
	private synchronized void append(byte[] line) throws IOException {
		Path parent = path.toAbsolutePath().getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		Files.write(path, line, StandardOpenOption.CREATE, StandardOpenOption.APPEND, StandardOpenOption.WRITE);
	}

	// "u_" + HMAC-SHA256(비밀값, user_id)의 16진수 앞 12자. 같은 사용자는 같은 키, 비밀값 없이는 되돌릴 수 없다.
	String pseudonym(UUID userId) {
		if (pseudonymKey == null || userId == null) {
			return null;
		}
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(pseudonymKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
			byte[] digest = mac.doFinal(userId.toString().getBytes(StandardCharsets.UTF_8));
			return "u_" + HexFormat.of().formatHex(digest).substring(0, PSEUDONYM_HEX_CHARS);
		}
		catch (NoSuchAlgorithmException | InvalidKeyException e) {
			return null;
		}
	}

}

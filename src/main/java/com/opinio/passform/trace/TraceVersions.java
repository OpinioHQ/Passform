package com.opinio.passform.trace;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import com.opinio.passform.llm.LlmModels;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

// 추적 기록의 versions 칸. 앱이 뜰 때 한 번 만든다.
// 프롬프트와 rag.yaml은 읽어서 해시만 낸다(판정 기준 파일이라 고치지 않는다, AGENTS 4절).
record TraceVersions(String commit, String promptVersion, Map<String, String> prompts, String rag,
		Map<String, String> models) {

	static final String UNKNOWN = "unknown";

	private static final Pattern PROMPT_VERSION = Pattern.compile("\\|\\s*prompt_version\\s*\\|\\s*([^|\\s]+)\\s*\\|");

	private static final Pattern COMMIT = Pattern.compile("[0-9a-f]{7,40}");

	// commit은 설정 값(운영 이미지는 빌드 인자)이 있으면 그 값, 없으면 git에 한 번 묻고, 그것도 안 되면 unknown이다.
	static TraceVersions load(String configuredCommit) {
		Map<String, String> prompts = new TreeMap<>();
		String promptVersion = null;
		try {
			for (Resource resource : new PathMatchingResourcePatternResolver()
				.getResources("classpath*:response_analysis/prompts/*.md")) {
				byte[] bytes = read(resource);
				prompts.put(resource.getFilename(), shortHash(bytes));
				if ("parse_query.md".equals(resource.getFilename())) {
					Matcher matcher = PROMPT_VERSION.matcher(new String(bytes, StandardCharsets.UTF_8));
					promptVersion = matcher.find() ? matcher.group(1) : null;
				}
			}
		}
		catch (IOException e) {
			prompts.clear();
		}
		String rag;
		try {
			rag = shortHash(read(new ClassPathResource("config/rag.yaml")));
		}
		catch (IOException e) {
			rag = null;
		}
		String commit = configuredCommit == null || configuredCommit.isBlank() ? gitCommit() : configuredCommit.strip();
		return new TraceVersions(commit, promptVersion, Map.copyOf(prompts), rag, LlmModels.byPurpose());
	}

	ObjectNode toNode(JsonMapper json) {
		ObjectNode node = json.createObjectNode();
		node.put("commit", commit);
		node.put("prompt_version", promptVersion);
		ObjectNode promptHashes = node.putObject("prompts");
		new TreeMap<>(prompts).forEach(promptHashes::put);
		node.put("rag", rag);
		ObjectNode modelIds = node.putObject("models");
		models.forEach(modelIds::put);
		return node;
	}

	private static byte[] read(Resource resource) throws IOException {
		try (InputStream input = resource.getInputStream()) {
			return input.readAllBytes();
		}
	}

	// 줄바꿈은 LF로 맞춘 뒤 잰다. Windows(core.autocrlf=true)와 운영 서버(Linux)가 같은 커밋에서 같은 값을 낸다.
	static String shortHash(byte[] bytes) {
		byte[] normalized = new String(bytes, StandardCharsets.UTF_8).replace("\r\n", "\n").getBytes(StandardCharsets.UTF_8);
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(normalized)).substring(0, 12);
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	// 로컬 개발에서만 쓰인다. 운영 이미지에는 .git이 없어 unknown이 되므로 빌드 인자로 넘긴다(deploy/README.md 7절).
	private static String gitCommit() {
		try {
			Process process = new ProcessBuilder("git", "rev-parse", "--short", "HEAD").redirectErrorStream(true).start();
			if (!process.waitFor(5, TimeUnit.SECONDS)) {
				process.destroyForcibly();
				return UNKNOWN;
			}
			String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
			return process.exitValue() == 0 && COMMIT.matcher(output).matches() ? output : UNKNOWN;
		}
		catch (IOException e) {
			return UNKNOWN;
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return UNKNOWN;
		}
	}

}

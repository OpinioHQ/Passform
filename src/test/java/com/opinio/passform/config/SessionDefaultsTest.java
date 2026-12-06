package com.opinio.passform.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.PropertiesPropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.mock.env.MockEnvironment;

// 세션 유지 시간의 기본값(사람 결정, #211)을 환경변수와 .env 없이 application.properties에서 읽는다(SecurityDefaultsTest와 같은 방식).
class SessionDefaultsTest {

	private final MockEnvironment defaults = new MockEnvironment();

	@BeforeEach
	void setUp() throws IOException {
		defaults.getPropertySources()
			.addFirst(new PropertiesPropertySource("application",
					PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"))));
	}

	private Duration duration(String name) {
		return Binder.get(defaults).bind(name, Duration.class).get();
	}

	@Test
	void 전역_세션_유휴_시간의_기본값은_12시간이다() {
		assertThat(duration("server.servlet.session.timeout")).isEqualTo(Duration.ofHours(12));
	}

	@Test
	void 로그인_뒤_최대_시간의_기본값은_24시간이다() {
		assertThat(duration("passform.session.max-age")).isEqualTo(Duration.ofHours(24));
	}

	@Test
	void 체험_세션의_유휴_시간은_24시간_그대로다() {
		assertThat(duration("passform.guest-trial.session-timeout")).isEqualTo(Duration.ofHours(24));
	}

}

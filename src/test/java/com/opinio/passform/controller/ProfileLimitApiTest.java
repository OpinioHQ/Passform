package com.opinio.passform.controller;

import static com.opinio.passform.support.TestData.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.opinio.passform.domain.user.Profile;
import com.opinio.passform.repository.ProfileRepository;
import com.opinio.passform.repository.UserRepository;
import com.opinio.passform.support.DatabaseTest;
import com.opinio.passform.support.TestData;

// 한 사용자의 프로필은 20개까지다(사람 결정). 넘는 추가는 400 invalid_request이고 아무것도 저장하지 않는다.
@Transactional
class ProfileLimitApiTest extends DatabaseTest {

	@Autowired
	private WebApplicationContext context;

	@Autowired
	private UserRepository users;

	@Autowired
	private ProfileRepository profiles;

	private MockMvc mockMvc;

	private UUID me;

	private UUID other;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		me = users.saveAndFlush(TestData.newUser()).getId();
		other = users.saveAndFlush(TestData.newUser()).getId();
	}

	private ResultActions create(UUID userId, String label) throws Exception {
		return mockMvc.perform(post("/me/profiles").with(user(userId.toString()))
			.with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"label\":\"" + label + "\",\"personal_info\":{\"name\":\"김가상\"}}"));
	}

	private void fill(UUID userId, int count) {
		for (int index = 0; index < count; index++) {
			profiles.save(new Profile(userId, "프로필 " + index, Map.of("name", "김가상"), NOW));
		}
		profiles.flush();
	}

	@Test
	void 상한보다_하나_적으면_추가된다() throws Exception {
		fill(me, Profile.MAX_PER_USER - 1);

		create(me, "마지막").andExpect(status().isCreated());

		assertThat(profiles.countByUserId(me)).isEqualTo(20);
	}

	@Test
	void 상한에_도달하면_추가는_400_invalid_request이고_저장하지_않는다() throws Exception {
		fill(me, Profile.MAX_PER_USER);

		create(me, "하나 더").andExpect(status().isBadRequest()).andExpect(content().json("""
				{"error":"invalid_request","reason":"profile_limit_reached","limit":20}
				""", JsonCompareMode.STRICT));

		assertThat(profiles.countByUserId(me)).isEqualTo(20);
	}

	@Test
	void profile_rejects_sensitive_key_상한에_도달해도_목록_밖_키는_unsupported_key가_먼저다() throws Exception {
		fill(me, Profile.MAX_PER_USER);

		mockMvc.perform(post("/me/profiles").with(user(me.toString()))
			.with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"label\":\"하나 더\",\"personal_info\":{\"resident_number\":\"000000-0000000\"}}"))
			.andExpect(status().isBadRequest())
			.andExpect(content().json("""
					{"error":"unsupported_key","keys":["resident_number"]}
					""", JsonCompareMode.STRICT));

		assertThat(profiles.countByUserId(me)).isEqualTo(20);
	}

	@Test
	void 상한은_사용자마다_따로_센다() throws Exception {
		fill(other, Profile.MAX_PER_USER);

		create(me, "내 것").andExpect(status().isCreated());
	}

	@Test
	void 하나를_지우면_다시_추가할_수_있다() throws Exception {
		fill(me, Profile.MAX_PER_USER);
		UUID first = profiles.findByUserIdOrderByCreatedAtDescIdAsc(me).get(0).getId();

		mockMvc.perform(delete("/me/profiles/" + first).with(user(me.toString())).with(csrf()))
			.andExpect(status().isNoContent());
		create(me, "다시").andExpect(status().isCreated());

		assertThat(profiles.countByUserId(me)).isEqualTo(20);
	}

}

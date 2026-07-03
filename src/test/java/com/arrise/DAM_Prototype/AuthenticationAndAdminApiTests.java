package com.arrise.DAM_Prototype;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.arrise.DAM_Prototype.group.AppGroup;
import com.arrise.DAM_Prototype.group.AppGroupRepository;
import com.arrise.DAM_Prototype.user.AppUser;
import com.arrise.DAM_Prototype.user.AppUserRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class AuthenticationAndAdminApiTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private AppUserRepository appUserRepository;

	@Autowired
	private AppGroupRepository appGroupRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Test
	void loginCreatesSessionAndLogoutInvalidatesSession() throws Exception {
		String suffix = UUID.randomUUID().toString();
		String username = "login-" + suffix;
		String rawPassword = "Password123!";

		AppUser user = new AppUser();
		user.setUsername(username);
		user.setEmail(username + "@example.test");
		user.setPasswordHash(passwordEncoder.encode(rawPassword));
		user.setLocalLoginEnabled(true);
		user.setEnabled(true);
		user.setLocked(false);
		appUserRepository.save(user);

		MvcResult csrfResult = mockMvc.perform(get("/api/csrf"))
				.andExpect(status().isOk())
				.andReturn();
		JsonNode csrfToken = objectMapper.readTree(csrfResult.getResponse().getContentAsString());
		MockHttpSession csrfSession = (MockHttpSession) csrfResult.getRequest().getSession(false);
		assertThat(csrfSession).isNotNull();

		MvcResult loginResult = mockMvc.perform(post("/login")
						.session(csrfSession)
						.header(csrfToken.get("headerName").asText(), csrfToken.get("token").asText())
						.contentType(MediaType.APPLICATION_FORM_URLENCODED)
						.param("username", username)
						.param("password", rawPassword))
				.andExpect(status().isNoContent())
				.andReturn();

		MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
		assertThat(session).isNotNull();

		mockMvc.perform(get("/api/me").session(session))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value(username));

		mockMvc.perform(post("/logout").session(session).with(csrf()))
				.andExpect(status().isNoContent());
		assertThat(session.isInvalid()).isTrue();
	}

	@Test
	@WithMockUser(authorities = "ROLE_ADMIN")
	void adminCanCreateUpdateAndDeactivateUsersAndGroups() throws Exception {
		String suffix = UUID.randomUUID().toString();
		String groupName = "ROLE_TEST_" + suffix;
		String username = "admin-created-" + suffix;
		String rawPassword = "Password123!";

		MvcResult groupResult = mockMvc.perform(post("/api/admin/groups")
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"name", groupName,
								"description", "Test access"
						))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.name").value(groupName))
				.andExpect(jsonPath("$.enabled").value(true))
				.andReturn();
		UUID groupId = UUID.fromString(objectMapper.readTree(groupResult.getResponse().getContentAsString()).get("id").asText());

		MvcResult userResult = mockMvc.perform(post("/api/admin/users")
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"username", username,
								"email", username + "@example.test",
								"password", rawPassword,
								"groupIds", List.of(groupId.toString())
						))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.username").value(username))
				.andExpect(jsonPath("$.passwordHash").doesNotExist())
				.andExpect(jsonPath("$.groups[0].name").value(groupName))
				.andReturn();
		UUID userId = UUID.fromString(objectMapper.readTree(userResult.getResponse().getContentAsString()).get("id").asText());

		AppUser persistedUser = appUserRepository.findByUsername(username).orElseThrow();
		assertThat(persistedUser.getPasswordHash()).isNotEqualTo(rawPassword);
		assertThat(passwordEncoder.matches(rawPassword, persistedUser.getPasswordHash())).isTrue();

		mockMvc.perform(put("/api/admin/users/{id}", userId)
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"username", username,
								"email", "updated-" + username + "@example.test",
								"localLoginEnabled", true,
								"enabled", true,
								"locked", true,
								"groupIds", List.of(groupId.toString())
						))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.locked").value(true));

		mockMvc.perform(post("/api/admin/users/{id}/deactivate", userId).with(csrf()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.enabled").value(false));

		mockMvc.perform(post("/api/admin/groups/{id}/deactivate", groupId).with(csrf()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.enabled").value(false));

		AppGroup persistedGroup = appGroupRepository.findById(groupId).orElseThrow();
		assertThat(persistedGroup.isEnabled()).isFalse();
	}

	@Test
	@WithMockUser(authorities = "ROLE_ADMIN")
	void stateChangingAdminEndpointsRequireCsrf() throws Exception {
		mockMvc.perform(post("/api/admin/groups")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of("name", "ROLE_NO_CSRF"))))
				.andExpect(status().isForbidden());
	}
}

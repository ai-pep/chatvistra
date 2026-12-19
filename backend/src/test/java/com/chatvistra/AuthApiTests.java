package com.chatvistra;

import java.util.List;
import java.util.UUID;

import com.chatvistra.config.ChatvistraProperties;
import com.chatvistra.conversation.ChatMessageRepository;
import com.chatvistra.conversation.Conversation;
import com.chatvistra.conversation.ConversationRepository;
import com.chatvistra.conversation.ConversationService;
import com.chatvistra.user.AppUserRepository;
import com.chatvistra.user.AuthUser;
import com.chatvistra.user.UserService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuthApiTests {

	@Autowired
	MockMvc mvc;

	@Autowired
	UserService userService;

	@Autowired
	ConversationService conversationService;

	@Autowired
	AppUserRepository users;

	@Autowired
	ConversationRepository conversations;

	@Autowired
	ChatMessageRepository messages;

	@Autowired
	PasswordEncoder passwordEncoder;

	@Autowired
	TransactionTemplate transaction;

	Cookie xsrf;

	@BeforeEach
	void setUp() throws Exception {
		messages.deleteAll();
		conversations.deleteAll();
		users.deleteAll();
		xsrf = fetchXsrfCookie();
	}

	/**
	 * Does what the browser app does: reads the XSRF-TOKEN cookie and echoes it in the X-XSRF-TOKEN header.
	 */
	private RequestPostProcessor csrf() {
		Cookie token = xsrf;
		return request -> {
			Cookie[] existing = request.getCookies() == null ? new Cookie[0] : request.getCookies();
			Cookie[] cookies = java.util.Arrays.copyOf(existing, existing.length + 1);
			cookies[existing.length] = token;
			request.setCookies(cookies);
			request.addHeader("X-XSRF-TOKEN", token.getValue());
			return request;
		};
	}

	private Cookie fetchXsrfCookie(Cookie... cookies) throws Exception {
		var request = get("/api/auth/me");
		if (cookies.length > 0) {
			request.cookie(cookies);
		}
		Cookie cookie = mvc.perform(request).andReturn().getResponse().getCookie("XSRF-TOKEN");
		assertThat(cookie).isNotNull();
		return cookie;
	}

	@Test
	void rejectsAnonymousRequestsAndIssuesCsrfCookie() throws Exception {
		mvc.perform(get("/api/conversations")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized()).andExpect(cookie().exists("XSRF-TOKEN"));
	}

	@Test
	void healthIsPublic() throws Exception {
		mvc.perform(get("/api/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
	}

	@Test
	void requiresCsrfToken() throws Exception {
		mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"bob@example.com\",\"password\":\"password123\"}")).andExpect(status().isForbidden());
		mvc.perform(post("/api/auth/register").cookie(xsrf).header("X-XSRF-TOKEN", "forged")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"bob@example.com\",\"password\":\"password123\"}")).andExpect(status().isForbidden());
	}

	@Test
	void registersSignsInAndSignsOut() throws Exception {
		mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"Bob@Example.com\",\"password\":\"password123\"}"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.email").value("bob@example.com"));

		mvc.perform(post("/api/auth/login").with(csrf()).param("email", "bob@example.com").param("password", "wrong-pass"))
			.andExpect(status().isUnauthorized());

		Cookie session = mvc
			.perform(post("/api/auth/login").with(csrf())
				.param("email", "BOB@example.com")
				.param("password", "password123"))
			.andExpect(status().isNoContent())
			.andReturn()
			.getResponse()
			.getCookie("SESSION");
		assertThat(session).isNotNull();
		xsrf = fetchXsrfCookie(session);

		mvc.perform(get("/api/auth/me").cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value("bob@example.com"));
		mvc.perform(post("/api/conversations").cookie(session).with(csrf())).andExpect(status().isCreated());
		mvc.perform(get("/api/conversations").cookie(session)).andExpect(jsonPath("$", hasSize(1)));

		mvc.perform(post("/api/auth/logout").cookie(session).with(csrf())).andExpect(status().isNoContent());
		mvc.perform(get("/api/auth/me").cookie(session)).andExpect(status().isUnauthorized());
	}

	@Test
	void validatesRegistration() throws Exception {
		userService.register("bob@example.com", "password123");

		mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"BOB@example.com\",\"password\":\"password123\"}")).andExpect(status().isConflict());
		mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"carol@example.com\",\"password\":\"short\"}")).andExpect(status().isBadRequest());
		mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"not-an-email\",\"password\":\"password123\"}")).andExpect(status().isBadRequest());
		mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"dave@example.com\",\"password\":\"" + "é".repeat(40) + "\"}"))
			.andExpect(status().isBadRequest());
	}

	@Test
	void hidesOtherUsersConversations() throws Exception {
		AuthUser alice = userService.register("alice@example.com", "password123");
		AuthUser mallory = userService.register("mallory@example.com", "password123");
		UUID id = conversationService.create(alice.id(), null).id();

		mvc.perform(get("/api/conversations").with(user(mallory))).andExpect(jsonPath("$", hasSize(0)));
		mvc.perform(get("/api/conversations/{id}/messages", id).with(user(mallory))).andExpect(status().isNotFound());
		mvc.perform(patch("/api/conversations/{id}", id).with(user(mallory)).with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"title\":\"Mine now\"}")).andExpect(status().isNotFound());
		mvc.perform(post("/api/conversations/{id}/messages", id).with(user(mallory)).with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"content\":\"Hi\"}")).andExpect(status().isNotFound());
		mvc.perform(post("/api/conversations/{id}/regenerate", id).with(user(mallory)).with(csrf()))
			.andExpect(status().isNotFound());
		mvc.perform(delete("/api/conversations/{id}", id).with(user(mallory)).with(csrf()))
			.andExpect(status().isNotFound());

		mvc.perform(get("/api/conversations").with(user(alice)))
			.andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].title").value("New chat"));
	}

	@Test
	void firstAccountClaimsChatsFromBeforeLogin() {
		UUID legacy = conversations.save(new Conversation(null, "gpt-4o-mini")).getId();

		AuthUser first = userService.register("first@example.com", "password123");
		AuthUser second = userService.register("second@example.com", "password123");

		assertThat(conversationService.list(first.id())).extracting("id").containsExactly(legacy);
		assertThat(conversationService.list(second.id())).isEmpty();
	}

	@Test
	void restrictsRegistrationToAllowedEmails() {
		ChatvistraProperties properties = new ChatvistraProperties(List.of("gpt-4o-mini"), 20, null,
				new ChatvistraProperties.Auth(List.of("Boss@Example.com")));
		UserService restricted = new UserService(users, conversations, passwordEncoder, properties);

		assertThatThrownBy(() -> restricted.register("eve@example.com", "password123"))
			.isInstanceOf(ResponseStatusException.class)
			.hasMessageContaining("not open");
		assertThat(transaction.execute(status -> restricted.register(" boss@example.com", "password123")).email())
			.isEqualTo("boss@example.com");
	}

}

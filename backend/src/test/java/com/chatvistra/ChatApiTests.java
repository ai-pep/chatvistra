package com.chatvistra;

import java.util.List;

import com.chatvistra.conversation.ChatMessageRepository;
import com.chatvistra.conversation.ConversationRepository;
import com.chatvistra.conversation.ConversationService;
import com.chatvistra.user.AppUserRepository;
import com.chatvistra.user.AuthUser;
import com.chatvistra.user.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import reactor.core.publisher.Flux;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class ChatApiTests {

	@Autowired
	ConversationService conversationService;

	@Autowired
	WebApplicationContext context;

	@Autowired
	UserService userService;

	@Autowired
	AppUserRepository users;

	MockMvc mvc;

	AuthUser alice;

	@Autowired
	ConversationRepository conversations;

	@Autowired
	ChatMessageRepository messages;

	@MockitoBean
	ChatModel chatModel;

	@BeforeEach
	void setUp() {
		messages.deleteAll();
		conversations.deleteAll();
		users.deleteAll();
		alice = userService.register("alice@example.com", "password123");
		mvc = MockMvcBuilders.webAppContextSetup(context)
			.apply(springSecurity())
			.defaultRequest(get("/").with(user(alice)).with(csrf()))
			.build();
		when(chatModel.getOptions()).thenReturn(ChatOptions.builder().build());
		when(chatModel.stream(any(Prompt.class)))
			.thenReturn(Flux.just(response("Hello"), response(" there"), response("!\n\n```java\ncode\n```")));
		when(chatModel.call(any(Prompt.class))).thenReturn(response("Friendly greeting"));
	}

	@Test
	void listsConfiguredModels() throws Exception {
		mvc.perform(get("/api/models"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.defaultModel").value("gpt-4o-mini"))
			.andExpect(jsonPath("$.models", hasSize(2)));
	}

	@Test
	void streamsAnswerAndSavesConversation() throws Exception {
		String id = createConversation();

		String body = stream(post("/api/conversations/{id}/messages", id).contentType(MediaType.APPLICATION_JSON)
			.content("{\"content\":\"Hi\"}"));

		assertThat(body).contains("event:token", "\"content\":\"Hello\"", "\"content\":\" there\"", "event:done",
				"event:title", "\"title\":\"Friendly greeting\"");

		mvc.perform(get("/api/conversations/{id}/messages", id))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(2)))
			.andExpect(jsonPath("$[0].role").value("USER"))
			.andExpect(jsonPath("$[0].content").value("Hi"))
			.andExpect(jsonPath("$[1].role").value("ASSISTANT"))
			.andExpect(jsonPath("$[1].content").value("Hello there!\n\n```java\ncode\n```"));

		mvc.perform(get("/api/conversations"))
			.andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].title").value("Friendly greeting"));
	}

	@Test
	void sendsHistoryWithSelectedModel() throws Exception {
		String id = createConversation();
		mvc.perform(patch("/api/conversations/{id}", id).contentType(MediaType.APPLICATION_JSON)
			.content("{\"model\":\"gpt-4o\"}")).andExpect(jsonPath("$.model").value("gpt-4o"));

		stream(post("/api/conversations/{id}/messages", id).contentType(MediaType.APPLICATION_JSON)
			.content("{\"content\":\"First\"}"));
		stream(post("/api/conversations/{id}/messages", id).contentType(MediaType.APPLICATION_JSON)
			.content("{\"content\":\"Second\"}"));

		ArgumentCaptor<Prompt> prompt = ArgumentCaptor.forClass(Prompt.class);
		verify(chatModel, atLeastOnce()).stream(prompt.capture());
		Prompt last = prompt.getValue();
		assertThat(last.getOptions().getModel()).isEqualTo("gpt-4o");
		assertThat(last.getInstructions()).extracting(m -> m.getText())
			.contains("First", "Hello there!\n\n```java\ncode\n```", "Second");
	}

	@Test
	void regenerateReplacesLastAnswer() throws Exception {
		String id = createConversation();
		stream(post("/api/conversations/{id}/messages", id).contentType(MediaType.APPLICATION_JSON)
			.content("{\"content\":\"Hi\"}"));
		when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(response("Another answer")));

		assertThat(stream(post("/api/conversations/{id}/regenerate", id))).contains("Another answer")
			.doesNotContain("event:title");

		mvc.perform(get("/api/conversations/{id}/messages", id))
			.andExpect(jsonPath("$", hasSize(2)))
			.andExpect(jsonPath("$[1].content").value("Another answer"));
	}

	@Test
	void failedRegenerateKeepsPreviousAnswer() throws Exception {
		String id = createConversation();
		stream(post("/api/conversations/{id}/messages", id).contentType(MediaType.APPLICATION_JSON)
			.content("{\"content\":\"Hi\"}"));
		when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.error(new IllegalStateException("timeout")));

		assertThat(stream(post("/api/conversations/{id}/regenerate", id))).contains("event:error");

		mvc.perform(get("/api/conversations/{id}/messages", id))
			.andExpect(jsonPath("$", hasSize(2)))
			.andExpect(jsonPath("$[1].content").value("Hello there!\n\n```java\ncode\n```"));
	}

	@Test
	void reportsEmptyAnswerAsError() throws Exception {
		String id = createConversation();
		when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(response("")));

		assertThat(stream(post("/api/conversations/{id}/messages", id).contentType(MediaType.APPLICATION_JSON)
			.content("{\"content\":\"Hi\"}"))).contains("event:error", "empty answer").doesNotContain("event:done");

		mvc.perform(get("/api/conversations/{id}/messages", id)).andExpect(jsonPath("$", hasSize(1)));
	}

	@Test
	void keepsTitleRenamedWhileAnswerStreams() throws Exception {
		String id = createConversation();
		when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.defer(() -> {
			conversationService.update(alice.id(), java.util.UUID.fromString(id), "My title", null);
			return Flux.just(response("Hello"));
		}));

		assertThat(stream(post("/api/conversations/{id}/messages", id).contentType(MediaType.APPLICATION_JSON)
			.content("{\"content\":\"Hi\"}"))).contains("\"title\":\"My title\"");

		mvc.perform(get("/api/conversations")).andExpect(jsonPath("$[0].title").value("My title"));
	}

	@Test
	void reportsModelErrorsAsEvent() throws Exception {
		String id = createConversation();
		when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.error(new IllegalStateException("401 Unauthorized")));

		assertThat(stream(post("/api/conversations/{id}/messages", id).contentType(MediaType.APPLICATION_JSON)
			.content("{\"content\":\"Hi\"}"))).contains("event:error", "OpenAI rejected the API key");
	}

	@Test
	void validatesInput() throws Exception {
		String id = createConversation();
		mvc.perform(post("/api/conversations/{id}/messages", id).contentType(MediaType.APPLICATION_JSON)
			.content("{\"content\":\"  \"}")).andExpect(status().isBadRequest());
		mvc.perform(post("/api/conversations").contentType(MediaType.APPLICATION_JSON)
			.content("{\"model\":\"unknown\"}")).andExpect(status().isBadRequest());
		mvc.perform(get("/api/conversations/{id}/messages", "00000000-0000-0000-0000-000000000000"))
			.andExpect(status().isNotFound());
	}

	@Test
	void renamesAndDeletesConversation() throws Exception {
		String id = createConversation();
		stream(post("/api/conversations/{id}/messages", id).contentType(MediaType.APPLICATION_JSON)
			.content("{\"content\":\"Hi\"}"));

		mvc.perform(patch("/api/conversations/{id}", id).contentType(MediaType.APPLICATION_JSON)
			.content("{\"title\":\"Renamed\"}")).andExpect(jsonPath("$.title").value("Renamed"));
		mvc.perform(delete("/api/conversations/{id}", id)).andExpect(status().isNoContent());
		mvc.perform(get("/api/conversations")).andExpect(jsonPath("$", hasSize(0)));
		assertThat(messages.count()).isZero();
	}

	private String createConversation() throws Exception {
		MvcResult result = mvc.perform(post("/api/conversations")).andExpect(status().isCreated()).andReturn();
		return com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id");
	}

	private String stream(org.springframework.test.web.servlet.RequestBuilder request) throws Exception {
		MvcResult result = mvc.perform(request).andExpect(request().asyncStarted()).andReturn();
		return mvc.perform(asyncDispatch(result)).andExpect(status().isOk()).andReturn().getResponse()
			.getContentAsString();
	}

	private static ChatResponse response(String text) {
		return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
	}

}

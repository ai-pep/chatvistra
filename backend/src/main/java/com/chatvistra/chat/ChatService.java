package com.chatvistra.chat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import com.chatvistra.conversation.ChatMessage;
import com.chatvistra.conversation.Conversation;
import com.chatvistra.conversation.ConversationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;

@Service
public class ChatService {

	private static final Logger log = LoggerFactory.getLogger(ChatService.class);

	private static final String TITLE_PROMPT = """
			Write a short title (at most 6 words) for a chat that starts with the user's message below.
			Reply with the title only, without quotes or punctuation at the end.
			""";

	private static final int MAX_TITLE_LENGTH = 60;

	private final ChatClient chatClient;

	private final ConversationService conversations;

	public ChatService(ChatClient chatClient, ConversationService conversations) {
		this.chatClient = chatClient;
		this.conversations = conversations;
	}

	public Flux<ServerSentEvent<ChatEvent>> send(UUID userId, UUID conversationId, String content) {
		Conversation conversation = conversations.owned(userId, conversationId);
		boolean firstMessage = conversations.isEmpty(conversationId);
		conversations.addMessage(conversationId, ChatMessage.Role.USER, content);
		return respond(conversation, firstMessage ? content : null, null);
	}

	public Flux<ServerSentEvent<ChatEvent>> regenerate(UUID userId, UUID conversationId) {
		Conversation conversation = conversations.owned(userId, conversationId);
		if (conversations.isEmpty(conversationId)) {
			throw new IllegalArgumentException("Conversation has no messages to regenerate");
		}
		return respond(conversation, null, conversations.lastAnswerId(conversationId));
	}

	private Flux<ServerSentEvent<ChatEvent>> respond(Conversation conversation, String titleSource,
			UUID replaces) {
		UUID id = conversation.getId();
		List<Message> history = conversations.history(id, replaces != null).stream().map(ChatService::toAiMessage).toList();
		StringBuilder answer = new StringBuilder();
		AtomicBoolean saved = new AtomicBoolean();

		Flux<ServerSentEvent<ChatEvent>> tokens = chatClient.prompt()
			.messages(history)
			.options(ChatOptions.builder().model(conversation.getModel()))
			.stream()
			.content()
			.doOnNext(answer::append)
			.map(token -> event("token", ChatEvent.token(token)));

		Mono<ServerSentEvent<ChatEvent>> done = Mono.fromCallable(() -> {
			if (answer.toString().isBlank()) {
				return event("error", ChatEvent.error("The model returned an empty answer. Please try again."));
			}
			saved.set(true);
			ChatMessage message = conversations.saveAnswer(id, answer.toString(), replaces);
			return event("done", ChatEvent.done(message.getId()));
		});

		Mono<ServerSentEvent<ChatEvent>> title = (titleSource == null) ? Mono.empty()
				: Mono.fromCallable(() -> generateTitle(titleSource, conversation.getModel()))
					.map(t -> conversations.applyGeneratedTitle(id, t))
					.map(t -> event("title", ChatEvent.title(t)));

		return tokens.concatWith(done.subscribeOn(Schedulers.boundedElastic()))
			.concatWith(title.subscribeOn(Schedulers.boundedElastic()))
			.doOnCancel(() -> savePartialAnswer(id, answer, saved, replaces))
			.onErrorResume(ex -> {
				log.error("Chat request failed for conversation {}", id, ex);
				savePartialAnswer(id, answer, saved, replaces);
				return Flux.just(event("error", ChatEvent.error(describe(ex))));
			});
	}

	private void savePartialAnswer(UUID id, StringBuilder answer, AtomicBoolean saved, UUID replaces) {
		if (!answer.isEmpty() && saved.compareAndSet(false, true)) {
			conversations.saveAnswer(id, answer.toString(), replaces);
		}
	}

	private String generateTitle(String firstMessage, String model) {
		try {
			String title = chatClient.prompt()
				.system(TITLE_PROMPT)
				.user(firstMessage)
				.options(ChatOptions.builder().model(model))
				.call()
				.content();
			if (title != null && !title.isBlank()) {
				return truncate(title.strip().replaceAll("^\"|\"$", ""));
			}
		}
		catch (RuntimeException ex) {
			log.warn("Title generation failed, falling back to message text", ex);
		}
		return truncate(firstMessage.strip().replaceAll("\\s+", " "));
	}

	private static String truncate(String text) {
		return text.length() <= MAX_TITLE_LENGTH ? text : text.substring(0, MAX_TITLE_LENGTH - 1) + "…";
	}

	private static String describe(Throwable ex) {
		String message = ex.getMessage();
		if (message != null && (message.contains("401") || message.toLowerCase().contains("api key"))) {
			return "OpenAI rejected the API key. Check OPENAI_API_KEY on the server.";
		}
		return "The AI service failed to answer. Please try again.";
	}

	private static Message toAiMessage(ChatMessage message) {
		return switch (message.getRole()) {
			case USER -> new UserMessage(message.getContent());
			case ASSISTANT -> new AssistantMessage(message.getContent());
		};
	}

	private static ServerSentEvent<ChatEvent> event(String name, ChatEvent data) {
		return ServerSentEvent.builder(data).event(name).build();
	}

}

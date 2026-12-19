package com.chatvistra.conversation;

import java.util.List;
import java.util.UUID;

import com.chatvistra.common.NotFoundException;
import com.chatvistra.config.ChatvistraProperties;
import com.chatvistra.conversation.ConversationDtos.ConversationResponse;
import com.chatvistra.conversation.ConversationDtos.MessageResponse;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ConversationService {

	private final ConversationRepository conversations;

	private final ChatMessageRepository messages;

	private final ChatvistraProperties properties;

	public ConversationService(ConversationRepository conversations, ChatMessageRepository messages,
			ChatvistraProperties properties) {
		this.conversations = conversations;
		this.messages = messages;
		this.properties = properties;
	}

	@Transactional(readOnly = true)
	public List<ConversationResponse> list(UUID userId) {
		return conversations.findAllByUserIdOrderByUpdatedAtDesc(userId)
			.stream()
			.map(ConversationResponse::from)
			.toList();
	}

	public ConversationResponse create(UUID userId, String model) {
		return ConversationResponse.from(conversations.save(new Conversation(userId, resolveModel(model))));
	}

	public ConversationResponse update(UUID userId, UUID id, String title, String model) {
		Conversation conversation = owned(userId, id);
		if (title != null && !title.isBlank()) {
			conversation.setTitle(title.strip());
		}
		if (model != null) {
			conversation.setModel(resolveModel(model));
		}
		return ConversationResponse.from(conversation);
	}

	/**
	 * Sets an automatically generated title unless the user renamed the chat meanwhile.
	 * @return the conversation's current title
	 */
	public String applyGeneratedTitle(UUID id, String title) {
		Conversation conversation = get(id);
		if (Conversation.DEFAULT_TITLE.equals(conversation.getTitle())) {
			conversation.setTitle(title);
		}
		return conversation.getTitle();
	}

	public void delete(UUID userId, UUID id) {
		Conversation conversation = owned(userId, id);
		messages.deleteByConversationId(id);
		conversations.delete(conversation);
	}

	/**
	 * Returns the conversation if it belongs to the user; other users' chats are reported as not found.
	 */
	@Transactional(readOnly = true)
	public Conversation owned(UUID userId, UUID id) {
		return conversations.findByIdAndUserId(id, userId)
			.orElseThrow(() -> new NotFoundException("Conversation not found: " + id));
	}

	@Transactional(readOnly = true)
	public Conversation get(UUID id) {
		return conversations.findById(id).orElseThrow(() -> new NotFoundException("Conversation not found: " + id));
	}

	@Transactional(readOnly = true)
	public List<MessageResponse> messages(UUID userId, UUID id) {
		owned(userId, id);
		return messages.findByConversationIdOrderByCreatedAtAsc(id).stream().map(MessageResponse::from).toList();
	}

	/**
	 * Returns the latest messages, oldest first. With {@code withoutLastAnswer}, a
	 * trailing assistant reply is left out so it can be generated again.
	 */
	@Transactional(readOnly = true)
	public List<ChatMessage> history(UUID id, boolean withoutLastAnswer) {
		List<ChatMessage> history = messages
			.findByConversationIdOrderByCreatedAtDesc(id, Limit.of(properties.historyLimit() + 1))
			.reversed();
		if (withoutLastAnswer && !history.isEmpty() && history.getLast().getRole() == ChatMessage.Role.ASSISTANT) {
			history = history.subList(0, history.size() - 1);
		}
		return history.subList(Math.max(0, history.size() - properties.historyLimit()), history.size());
	}

	@Transactional(readOnly = true)
	public boolean isEmpty(UUID id) {
		return messages.countByConversationId(id) == 0;
	}

	public ChatMessage addMessage(UUID id, ChatMessage.Role role, String content) {
		Conversation conversation = get(id);
		conversation.touch();
		return messages.save(new ChatMessage(id, role, content));
	}

	/**
	 * Returns the id of the trailing assistant reply, if the conversation ends with one.
	 */
	@Transactional(readOnly = true)
	public UUID lastAnswerId(UUID id) {
		return messages.findFirstByConversationIdOrderByCreatedAtDesc(id)
			.filter(last -> last.getRole() == ChatMessage.Role.ASSISTANT)
			.map(ChatMessage::getId)
			.orElse(null);
	}

	/**
	 * Saves an assistant reply, deleting the reply with id {@code replaces} if given.
	 */
	public ChatMessage saveAnswer(UUID id, String content, UUID replaces) {
		if (replaces != null) {
			messages.deleteById(replaces);
		}
		return addMessage(id, ChatMessage.Role.ASSISTANT, content);
	}

	private String resolveModel(String model) {
		if (model == null || model.isBlank()) {
			return properties.defaultModel();
		}
		if (!properties.models().contains(model)) {
			throw new IllegalArgumentException("Unsupported model: " + model);
		}
		return model;
	}

}

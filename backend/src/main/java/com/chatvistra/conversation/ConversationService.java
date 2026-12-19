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
	public List<ConversationResponse> list() {
		return conversations.findAllByOrderByUpdatedAtDesc().stream().map(ConversationResponse::from).toList();
	}

	public ConversationResponse create(String model) {
		return ConversationResponse.from(conversations.save(new Conversation(resolveModel(model))));
	}

	public ConversationResponse update(UUID id, String title, String model) {
		Conversation conversation = get(id);
		if (title != null && !title.isBlank()) {
			conversation.setTitle(title.strip());
		}
		if (model != null) {
			conversation.setModel(resolveModel(model));
		}
		return ConversationResponse.from(conversation);
	}

	public void delete(UUID id) {
		Conversation conversation = get(id);
		messages.deleteByConversationId(id);
		conversations.delete(conversation);
	}

	@Transactional(readOnly = true)
	public Conversation get(UUID id) {
		return conversations.findById(id).orElseThrow(() -> new NotFoundException("Conversation not found: " + id));
	}

	@Transactional(readOnly = true)
	public List<MessageResponse> messages(UUID id) {
		get(id);
		return messages.findByConversationIdOrderByCreatedAtAsc(id).stream().map(MessageResponse::from).toList();
	}

	@Transactional(readOnly = true)
	public List<ChatMessage> history(UUID id) {
		return messages.findByConversationIdOrderByCreatedAtDesc(id, Limit.of(properties.historyLimit()))
			.reversed();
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
	 * Removes the latest assistant reply so it can be generated again.
	 * @return {@code true} if the conversation now ends with a user message
	 */
	public boolean removeLastAnswer(UUID id) {
		get(id);
		var last = messages.findFirstByConversationIdOrderByCreatedAtDesc(id);
		if (last.isEmpty()) {
			return false;
		}
		if (last.get().getRole() == ChatMessage.Role.ASSISTANT) {
			messages.delete(last.get());
		}
		return true;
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

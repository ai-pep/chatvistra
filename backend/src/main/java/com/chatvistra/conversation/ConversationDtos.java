package com.chatvistra.conversation;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class ConversationDtos {

	private ConversationDtos() {
	}

	public record ConversationResponse(UUID id, String title, String model, Instant createdAt, Instant updatedAt) {

		static ConversationResponse from(Conversation c) {
			return new ConversationResponse(c.getId(), c.getTitle(), c.getModel(), c.getCreatedAt(), c.getUpdatedAt());
		}

	}

	public record MessageResponse(UUID id, ChatMessage.Role role, String content, Instant createdAt) {

		static MessageResponse from(ChatMessage m) {
			return new MessageResponse(m.getId(), m.getRole(), m.getContent(), m.getCreatedAt());
		}

	}

	public record CreateConversationRequest(String model) {
	}

	public record UpdateConversationRequest(@Size(min = 1, max = 200) String title, String model) {
	}

	public record SendMessageRequest(@NotBlank @Size(max = 20000) String content) {
	}

	public record ModelsResponse(String defaultModel, List<String> models) {
	}

}

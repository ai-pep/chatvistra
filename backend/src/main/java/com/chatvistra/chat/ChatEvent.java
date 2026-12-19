package com.chatvistra.chat;

import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ChatEvent(String content, UUID messageId, String title, String error) {

	static ChatEvent token(String content) {
		return new ChatEvent(content, null, null, null);
	}

	static ChatEvent done(UUID messageId) {
		return new ChatEvent(null, messageId, null, null);
	}

	static ChatEvent title(String title) {
		return new ChatEvent(null, null, title, null);
	}

	static ChatEvent error(String error) {
		return new ChatEvent(null, null, null, error);
	}

}

package com.chatvistra.chat;

import java.util.UUID;

import com.chatvistra.conversation.ConversationDtos.SendMessageRequest;
import jakarta.validation.Valid;
import reactor.core.publisher.Flux;

import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/conversations/{id}")
public class ChatController {

	private final ChatService chatService;

	public ChatController(ChatService chatService) {
		this.chatService = chatService;
	}

	@PostMapping(path = "/messages", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public Flux<ServerSentEvent<ChatEvent>> send(@PathVariable UUID id, @Valid @RequestBody SendMessageRequest request) {
		return chatService.send(id, request.content().strip());
	}

	@PostMapping(path = "/regenerate", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public Flux<ServerSentEvent<ChatEvent>> regenerate(@PathVariable UUID id) {
		return chatService.regenerate(id);
	}

}

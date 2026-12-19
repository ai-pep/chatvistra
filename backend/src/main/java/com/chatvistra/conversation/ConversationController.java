package com.chatvistra.conversation;

import java.util.List;
import java.util.UUID;

import com.chatvistra.config.ChatvistraProperties;
import com.chatvistra.conversation.ConversationDtos.ConversationResponse;
import com.chatvistra.conversation.ConversationDtos.CreateConversationRequest;
import com.chatvistra.conversation.ConversationDtos.MessageResponse;
import com.chatvistra.conversation.ConversationDtos.ModelsResponse;
import com.chatvistra.conversation.ConversationDtos.UpdateConversationRequest;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ConversationController {

	private final ConversationService service;

	private final ChatvistraProperties properties;

	public ConversationController(ConversationService service, ChatvistraProperties properties) {
		this.service = service;
		this.properties = properties;
	}

	@GetMapping("/models")
	public ModelsResponse models() {
		return new ModelsResponse(properties.defaultModel(), properties.models());
	}

	@GetMapping("/conversations")
	public List<ConversationResponse> list() {
		return service.list();
	}

	@PostMapping("/conversations")
	@ResponseStatus(HttpStatus.CREATED)
	public ConversationResponse create(@RequestBody(required = false) CreateConversationRequest request) {
		return service.create(request == null ? null : request.model());
	}

	@PatchMapping("/conversations/{id}")
	public ConversationResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateConversationRequest request) {
		return service.update(id, request.title(), request.model());
	}

	@DeleteMapping("/conversations/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@PathVariable UUID id) {
		service.delete(id);
	}

	@GetMapping("/conversations/{id}/messages")
	public List<MessageResponse> messages(@PathVariable UUID id) {
		return service.messages(id);
	}

}

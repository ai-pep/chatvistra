package com.chatvistra.conversation;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, UUID> {

	List<ChatMessage> findByConversationIdOrderByCreatedAtAsc(UUID conversationId);

	List<ChatMessage> findByConversationIdOrderByCreatedAtDesc(UUID conversationId, Limit limit);

	Optional<ChatMessage> findFirstByConversationIdOrderByCreatedAtDesc(UUID conversationId);

	long countByConversationId(UUID conversationId);

	void deleteByConversationId(UUID conversationId);

}

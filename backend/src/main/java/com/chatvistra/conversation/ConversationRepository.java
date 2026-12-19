package com.chatvistra.conversation;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ConversationRepository extends JpaRepository<Conversation, UUID> {

	List<Conversation> findAllByUserIdOrderByUpdatedAtDesc(UUID userId);

	Optional<Conversation> findByIdAndUserId(UUID id, UUID userId);

	@Modifying
	@Query("update Conversation c set c.userId = :userId where c.userId is null")
	int claimUnowned(UUID userId);

}

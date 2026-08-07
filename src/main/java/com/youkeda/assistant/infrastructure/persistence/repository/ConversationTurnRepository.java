package com.youkeda.assistant.infrastructure.persistence.repository;

import com.youkeda.assistant.platform.memory.conversation.model.ConversationTurn;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;

public interface ConversationTurnRepository extends JpaRepository<ConversationTurn, String> {
    Optional<ConversationTurn> findTopByUserIdOrderBySequenceDesc(String userId);
    List<ConversationTurn> findTop50ByUserIdOrderBySequenceDesc(String userId);
}

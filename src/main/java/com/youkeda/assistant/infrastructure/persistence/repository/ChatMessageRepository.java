package com.youkeda.assistant.infrastructure.persistence.repository;

import com.youkeda.assistant.platform.memory.conversation.model.ChatMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import java.time.LocalDateTime;

public interface ChatMessageRepository extends JpaRepository<ChatMessage,Long> {
    //按时间倒序取最近 100 条（50轮 × 2条）
    List<ChatMessage> findTop500ByUserIdOrderByIdDesc(String userId);

    List<ChatMessage> findTop500ByUserIdAndTimestampGreaterThanEqualAndTurnIdNotOrderByIdAsc(
            String userId, LocalDateTime timestamp, String turnId);

    List<ChatMessage> findTop500ByUserIdAndIdGreaterThanAndTurnIdNotOrderByIdAsc(
            String userId, Long id, String turnId);

    Optional<ChatMessage> findByUserIdAndExternalMessageId(String userId, String externalMessageId);

    List<ChatMessage> findByUserIdAndIdLessThanOrderByIdDesc(
            String userId, Long id, Pageable pageable);

    List<ChatMessage> findByUserIdAndTurnIdOrderByMessageSequenceAsc(String userId, String turnId);

    List<ChatMessage> findByUserIdAndTurnIdInOrderByTurnSequenceAscMessageSequenceAsc(
            String userId, List<String> turnIds);

    List<ChatMessage> findTop20ByUserIdAndContentContainingIgnoreCaseOrderByIdDesc(
            String userId, String keyword);

    long countByUserId(String userId);
}

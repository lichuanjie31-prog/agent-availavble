package com.youkeda.assistant.infrastructure.persistence.repository;

import com.youkeda.assistant.channel.web.conversation.WebConversation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Web 会话持久化。
 */
public interface WebConversationRepository extends JpaRepository<WebConversation, Long> {

    Page<WebConversation> findByOwnerIdAndStatusNotOrderByUpdatedAtDesc(
            String ownerId, WebConversation.Status status, Pageable pageable);

    Page<WebConversation> findByOwnerIdAndStatusNotAndTitleContainingIgnoreCaseOrderByUpdatedAtDesc(
            String ownerId, WebConversation.Status status, String title, Pageable pageable);

    List<WebConversation> findByOwnerIdAndOwnerTypeAndStatus(
            String ownerId, String ownerType, WebConversation.Status status);
}

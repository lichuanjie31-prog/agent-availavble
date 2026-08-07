package com.youkeda.assistant.infrastructure.persistence.repository;

import com.youkeda.assistant.channel.web.attachment.WebAttachment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WebAttachmentRepository extends JpaRepository<WebAttachment, Long> {

    List<WebAttachment> findByConversationIdAndStatusNotOrderByCreatedAtAsc(
            Long conversationId, WebAttachment.Status status);

    Optional<WebAttachment> findByIdAndConversationId(Long id, Long conversationId);
}

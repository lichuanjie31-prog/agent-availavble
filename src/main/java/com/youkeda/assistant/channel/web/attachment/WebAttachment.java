package com.youkeda.assistant.channel.web.attachment;

import com.youkeda.assistant.channel.web.WebResourceOwner;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.Instant;

@Entity
@Table(name = "web_attachment", indexes = {
        @Index(name = "idx_wa_conversation_status", columnList = "conversationId,status"),
        @Index(name = "idx_wa_owner_created", columnList = "ownerId,createdAt")
})
@Data
public class WebAttachment implements WebResourceOwner {

    public enum Status { UPLOADING, PROCESSING, READY, FAILED, DELETED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long conversationId;

    @Column(nullable = false, length = 128)
    private String ownerId;

    @Column(nullable = false, length = 255)
    private String fileName;

    @Column(nullable = false, unique = true, length = 64)
    private String storageKey;

    @Column(nullable = false, length = 128)
    private String contentType;

    @Column(nullable = false)
    private long size;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Status status;

    @Column(length = 500)
    private String errorMessage;

    @Lob
    @Column(columnDefinition = "LONGTEXT")
    private String extractedText;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Override
    public String ownerId() {
        return ownerId;
    }
}

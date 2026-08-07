package com.youkeda.assistant.platform.memory.conversation.model;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Entity
@Table(name = "long_term_memory", indexes = {
        @Index(name = "idx_memory_user_key", columnList = "userId,memoryKey,active"),
        @Index(name = "idx_memory_user_updated", columnList = "userId,updatedAt")
})
@Data
public class LongTermMemory {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private String userId;
    @Column(nullable = false)
    private String memoryKey;
    @Column(length = 32)
    private String category;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String memoryValue;
    private String sourceMessageId;
    private String sourceTurnId;
    private Double confidence;
    private Boolean active;
    private Long supersededById;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime lastAccessedAt;
    private LocalDateTime expiresAt;
}

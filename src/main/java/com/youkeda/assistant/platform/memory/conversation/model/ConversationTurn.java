package com.youkeda.assistant.platform.memory.conversation.model;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Entity
@Table(name = "conversation_turn", indexes =
        @Index(name = "idx_turn_user_sequence", columnList = "userId,sequence"))
@Data
public class ConversationTurn {
    public enum Status { PROCESSING, COMPLETED, FAILED }
    public enum DeliveryStatus { PENDING, DELIVERED, FAILED }

    @Id
    private String id;
    @Column(nullable = false)
    private String userId;
    @Column(nullable = false)
    private Long sequence;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;
    private LocalDateTime createdAt;
    private LocalDateTime completedAt;
    @Enumerated(EnumType.STRING)
    private DeliveryStatus deliveryStatus;
    private Integer deliveryAttempts;
    private LocalDateTime deliveredAt;
    @Column(columnDefinition = "TEXT")
    private String lastDeliveryError;
}

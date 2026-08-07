package com.youkeda.assistant.feature.chat.tool.reminder;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "reminder", indexes = {
        @Index(name = "idx_reminder_due", columnList = "status,nextAttemptAt,triggerTime"),
        @Index(name = "idx_reminder_user", columnList = "userId,status,triggerTime")
}, uniqueConstraints = @UniqueConstraint(name = "uk_reminder_idempotency", columnNames = "idempotencyKey"))
@Getter
@Setter
public class Reminder {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 256)
    private String userId;

    @Column(length = 256)
    private String deliveryKey;

    @Column(nullable = false, length = 500)
    private String content;

    @Column(nullable = false)
    private Instant triggerTime;

    @Column(nullable = false, length = 64)
    private String zoneId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReminderStatus status;

    @Column(nullable = false, unique = true, length = 300)
    private String idempotencyKey;

    @Column(length = 64)
    private String sourceTurnId;

    @Column(nullable = false)
    private int attemptCount;

    private Instant nextAttemptAt;
    private Instant claimedAt;
    private Instant deliveredAt;
    private Instant createdAt;
    private Instant updatedAt;

    @Column(columnDefinition = "TEXT")
    private String lastError;
}

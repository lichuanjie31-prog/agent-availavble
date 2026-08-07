package com.youkeda.assistant.feature.learning.domain;

import java.util.Objects;

/** Channel-neutral message emitted by a learning use case or job. */
public record LearningMessage(String recipientId, MessageType type,
                              String content, String idempotencyKey) {
    public LearningMessage {
        recipientId = required(recipientId, "recipientId");
        type = Objects.requireNonNull(type, "type must not be null");
        content = required(content, "content");
        idempotencyKey = required(idempotencyKey, "idempotencyKey");
    }

    private static String required(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return value;
    }

    public enum MessageType {
        REMINDER, CONFIRMATION, DAILY_TASK, WEEKLY_REVIEW, RESULT
    }
}

package com.youkeda.assistant.feature.learning.application.runtime;

import java.time.Instant;
import java.util.Objects;

public record CourseLearningMessageDelivery(
        String idempotencyKey,
        String receiver,
        String message,
        CourseLearningDeliveryStatus status,
        int retryCount,
        Instant createdAt,
        Instant lastAttemptAt,
        Instant deliveredAt,
        String lastError
) {
    public CourseLearningMessageDelivery {
        idempotencyKey = Objects.requireNonNull(idempotencyKey);
        receiver = Objects.requireNonNull(receiver);
        message = Objects.requireNonNull(message);
        status = Objects.requireNonNull(status);
        createdAt = Objects.requireNonNull(createdAt);
        if (retryCount < 0) {
            throw new IllegalArgumentException(
                    "retryCount must not be negative"
            );
        }
    }

    public static CourseLearningMessageDelivery pending(
            String key,
            String receiver,
            String message,
            Instant now
    ) {
        return new CourseLearningMessageDelivery(
                key,
                receiver,
                message,
                CourseLearningDeliveryStatus.PENDING,
                0,
                now,
                null,
                null,
                null
        );
    }
}

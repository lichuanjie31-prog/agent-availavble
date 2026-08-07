package com.youkeda.assistant.feature.learning.application.runtime;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CourseLearningDeliveryStore {

    CourseLearningMessageDelivery prepare(
            String receiver,
            String message,
            String idempotencyKey,
            Instant now
    );

    void markDelivered(String idempotencyKey, Instant now);

    void markFailed(
            String idempotencyKey,
            String error,
            Instant now
    );

    Optional<CourseLearningMessageDelivery> delivery(
            String idempotencyKey
    );

    List<CourseLearningMessageDelivery> pendingDeliveries();
}

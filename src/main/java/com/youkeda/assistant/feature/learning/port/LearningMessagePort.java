package com.youkeda.assistant.feature.learning.port;

import com.youkeda.assistant.feature.learning.domain.LearningMessage;

/** Delivers channel-neutral learning messages. */
public interface LearningMessagePort {
    DeliveryResult send(LearningMessage message);

    default int retryPending(int limit) {
        return 0;
    }

    record DeliveryResult(Status status, String safeError) {
        public DeliveryResult {
            if (status == null) throw new IllegalArgumentException("status must not be null");
            safeError = safeError == null ? "" : safeError;
        }

        public static DeliveryResult delivered() {
            return new DeliveryResult(Status.DELIVERED, "");
        }

        public enum Status { DELIVERED, ALREADY_DELIVERED, TEMPORARILY_UNAVAILABLE }
    }
}

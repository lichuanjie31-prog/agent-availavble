package com.youkeda.assistant.feature.learning.domain;

import java.util.Objects;

/** Structured learning-model request without provider SDK types. */
public record LearningModelRequest(Purpose purpose, String prompt) {
    public LearningModelRequest {
        purpose = Objects.requireNonNull(purpose, "purpose must not be null");
        if (prompt == null || prompt.isBlank()) {
            throw new IllegalArgumentException("prompt must not be blank");
        }
    }

    public enum Purpose {
        INTENT_ANALYSIS, PLAN_GENERATION, LEARNING_ADVICE, STATUS_DIAGNOSIS
    }
}

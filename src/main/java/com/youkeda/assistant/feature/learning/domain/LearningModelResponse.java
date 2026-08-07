package com.youkeda.assistant.feature.learning.domain;

/** Provider-neutral model output consumed inside the learning feature. */
public record LearningModelResponse(String content) {
    public LearningModelResponse {
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("content must not be blank");
        }
    }
}

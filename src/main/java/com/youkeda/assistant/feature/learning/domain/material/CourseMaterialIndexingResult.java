package com.youkeda.assistant.feature.learning.domain.material;

import java.util.Objects;

public record CourseMaterialIndexingResult(
        boolean completed, CourseMaterialIndexingState state, String message) {
    public CourseMaterialIndexingResult {
        state = Objects.requireNonNull(state, "state must not be null");
        message = message == null ? "" : message;
    }

    public static CourseMaterialIndexingResult completed(CourseMaterialIndexingState state) {
        return new CourseMaterialIndexingResult(true, state, "课程资料已完成向量入库。");
    }

    public static CourseMaterialIndexingResult paused(CourseMaterialIndexingState state, String message) {
        return new CourseMaterialIndexingResult(false, state, message);
    }
}

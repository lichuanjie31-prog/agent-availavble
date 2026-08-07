package com.youkeda.assistant.feature.learning.application.runtime;

import java.time.LocalDate;
import java.util.Objects;

public record CourseLearningActivity(
        String id,
        String courseId,
        LocalDate occurredOn,
        CourseLearningActivityType type,
        int quantity
) {
    public CourseLearningActivity {
        id = Objects.requireNonNull(id);
        courseId = Objects.requireNonNull(courseId);
        occurredOn = Objects.requireNonNull(occurredOn);
        type = Objects.requireNonNull(type);
        if (quantity < 1) {
            throw new IllegalArgumentException(
                    "quantity must be positive"
            );
        }
    }
}

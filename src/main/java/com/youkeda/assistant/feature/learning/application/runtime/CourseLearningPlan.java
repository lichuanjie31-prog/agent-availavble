package com.youkeda.assistant.feature.learning.application.runtime;


import java.time.DayOfWeek;
import java.util.Objects;

public record CourseLearningPlan(
        String accountId,
        String courseId,
        DayOfWeek weeklyReviewDay,
        int availableMinutes
) {
    public CourseLearningPlan {
        accountId = Objects.requireNonNull(accountId);
        courseId = Objects.requireNonNull(courseId);
        weeklyReviewDay = Objects.requireNonNull(weeklyReviewDay);
        if (availableMinutes < 10) {
            throw new IllegalArgumentException(
                    "availableMinutes must be at least 10"
            );
        }
    }
}

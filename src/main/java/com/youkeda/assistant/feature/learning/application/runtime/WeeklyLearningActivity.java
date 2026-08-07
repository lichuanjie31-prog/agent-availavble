package com.youkeda.assistant.feature.learning.application.runtime;

import java.time.LocalDate;

public record WeeklyLearningActivity(
        String courseId,
        LocalDate weekStart,
        int newMaterialCount,
        int plannedTaskCount,
        int completedTaskCount,
        int wrongQuestionCount
) {
    public boolean hasEvidence() {
        return newMaterialCount > 0
                || plannedTaskCount > 0
                || completedTaskCount > 0
                || wrongQuestionCount > 0;
    }
}

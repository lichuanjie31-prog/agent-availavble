package com.youkeda.assistant.feature.learning.application.review;

import com.youkeda.assistant.feature.learning.domain.diagnosis.WeaknessAssessment;


import java.time.LocalDate;
import java.util.List;

public record WeeklyLearningSnapshot(
        String courseId,
        LocalDate weekStart,
        int newMaterialCount,
        int plannedTaskCount,
        int completedTaskCount,
        int wrongQuestionCount,
        List<WeaknessAssessment> weaknesses
) {
    public WeeklyLearningSnapshot(
            String courseId,
            LocalDate weekStart,
            int newMaterialCount,
            int plannedTaskCount,
            int completedTaskCount,
            List<WeaknessAssessment> weaknesses
    ) {
        this(
                courseId,
                weekStart,
                newMaterialCount,
                plannedTaskCount,
                completedTaskCount,
                0,
                weaknesses
        );
    }

    public WeeklyLearningSnapshot {
        weaknesses = List.copyOf(weaknesses);
    }
}

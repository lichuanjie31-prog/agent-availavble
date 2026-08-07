package com.youkeda.assistant.feature.learning.application.runtime;

import com.youkeda.assistant.feature.learning.domain.diagnosis.KnowledgePointPerformance;
import com.youkeda.assistant.feature.learning.application.review.WeeklyLearningSnapshot;


import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface CourseLearningDataSource {

    Optional<WeeklyLearningSnapshot> weeklySnapshot(
            String courseId,
            LocalDate weekStart
    );

    List<KnowledgePointPerformance> performances(
            String courseId
    );

    Optional<LocalDate> examDate(String courseId);

    default WeeklyLearningActivity weeklyActivity(
            String courseId,
            LocalDate weekStart
    ) {
        return new WeeklyLearningActivity(
                courseId,
                weekStart,
                0,
                0,
                0,
                0
        );
    }

    default List<CourseLearningPlan> activePlans() {
        return List.of();
    }
}

package com.youkeda.assistant.feature.learning.port;

import java.time.LocalDate;

public interface LearningProgressRepository {
    void record(LearningActivityData activity);
    WeeklyProgressData weekly(String courseId, LocalDate weekStart);

    record LearningActivityData(
            String activityId, String courseId, LocalDate date, String type, int value) {}

    record WeeklyProgressData(
            String courseId, LocalDate weekStart, int newMaterialCount,
            int plannedTaskCount, int completedTaskCount, int wrongQuestionCount) {}
}

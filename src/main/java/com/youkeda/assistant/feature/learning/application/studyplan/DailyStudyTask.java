package com.youkeda.assistant.feature.learning.application.studyplan;


public record DailyStudyTask(
        String knowledgePointId,
        String title,
        int practiceCount,
        int estimatedMinutes,
        double priorityScore
) {
}

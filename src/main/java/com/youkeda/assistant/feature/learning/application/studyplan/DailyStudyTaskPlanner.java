package com.youkeda.assistant.feature.learning.application.studyplan;

import com.youkeda.assistant.feature.learning.domain.diagnosis.WeaknessAssessment;


import java.util.List;

public final class DailyStudyTaskPlanner {

    public List<DailyStudyTask> plan(
            List<WeaknessAssessment> assessments,
            int availableMinutes
    ) {
        if (availableMinutes < 10) {
            throw new IllegalArgumentException(
                    "availableMinutes must be at least 10"
            );
        }

        int taskCount = Math.min(3, assessments.size());
        int minutesPerTask = Math.max(
                10,
                availableMinutes / Math.max(1, taskCount)
        );

        return assessments.stream()
                .limit(taskCount)
                .map(value -> new DailyStudyTask(
                        value.knowledgePointId(),
                        "复习“%s”并完成针对性练习".formatted(
                                value.name()
                        ),
                        value.score() >= 70 ? 8 : 5,
                        minutesPerTask,
                        value.score()
                ))
                .toList();
    }
}

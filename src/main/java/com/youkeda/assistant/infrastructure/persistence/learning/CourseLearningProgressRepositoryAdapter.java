package com.youkeda.assistant.infrastructure.persistence.learning;

import com.youkeda.assistant.feature.learning.application.runtime.CourseLearningActivity;
import com.youkeda.assistant.feature.learning.application.runtime.CourseLearningActivityRecorder;
import com.youkeda.assistant.feature.learning.application.runtime.CourseLearningActivityType;
import com.youkeda.assistant.feature.learning.application.runtime.CourseLearningDataSource;
import com.youkeda.assistant.feature.learning.port.LearningProgressRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Component
@ConditionalOnProperty(prefix = "agent.loop.course-learning", name = "enabled",
        havingValue = "true")
public final class CourseLearningProgressRepositoryAdapter
        implements LearningProgressRepository {
    private final CourseLearningDataSource source;
    private final CourseLearningActivityRecorder recorder;

    public CourseLearningProgressRepositoryAdapter(CourseLearningDataSource source,
                                                   CourseLearningActivityRecorder recorder) {
        this.source = source;
        this.recorder = recorder;
    }

    @Override public void record(LearningActivityData value) {
        recorder.recordActivity(new CourseLearningActivity(value.activityId(), value.courseId(),
                value.date(), CourseLearningActivityType.valueOf(value.type()), value.value()));
    }

    @Override public WeeklyProgressData weekly(String courseId, LocalDate weekStart) {
        var value = source.weeklyActivity(courseId, weekStart);
        return new WeeklyProgressData(value.courseId(), value.weekStart(),
                value.newMaterialCount(), value.plannedTaskCount(),
                value.completedTaskCount(), value.wrongQuestionCount());
    }
}

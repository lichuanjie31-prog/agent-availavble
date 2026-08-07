package com.youkeda.assistant.feature.learning.application.runtime;

public interface CourseLearningActivityRecorder {

    void recordActivity(CourseLearningActivity activity);

    CourseLearningActivityRecorder NO_OP = ignored -> {
    };
}

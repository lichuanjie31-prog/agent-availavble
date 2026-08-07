package com.youkeda.assistant.feature.learning.domain.diagnosis;


import java.util.Objects;

public record KnowledgePointPerformance(
        String knowledgePointId,
        String name,
        int attempts,
        int wrongAnswers,
        int repeatedWrongAnswers,
        double importance
) {
    public KnowledgePointPerformance {
        knowledgePointId = Objects.requireNonNull(
                knowledgePointId,
                "knowledgePointId must not be null"
        );
        name = Objects.requireNonNull(name, "name must not be null");
        if (attempts < 0 || wrongAnswers < 0
                || repeatedWrongAnswers < 0
                || wrongAnswers > attempts
                || repeatedWrongAnswers > wrongAnswers) {
            throw new IllegalArgumentException("invalid answer statistics");
        }
        if (importance < 0 || importance > 1) {
            throw new IllegalArgumentException("importance must be between 0 and 1");
        }
    }
}

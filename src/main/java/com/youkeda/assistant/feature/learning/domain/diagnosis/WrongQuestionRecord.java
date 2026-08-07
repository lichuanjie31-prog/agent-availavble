package com.youkeda.assistant.feature.learning.domain.diagnosis;


import java.time.Instant;
import java.util.Objects;

public record WrongQuestionRecord(
        String questionId,
        String courseId,
        String knowledgePointId,
        String knowledgePointName,
        boolean correct,
        double importance,
        Instant answeredAt
) {
    public WrongQuestionRecord {
        questionId = Objects.requireNonNull(questionId);
        courseId = Objects.requireNonNull(courseId);
        knowledgePointId = Objects.requireNonNull(knowledgePointId);
        knowledgePointName = Objects.requireNonNull(knowledgePointName);
        answeredAt = Objects.requireNonNull(answeredAt);
        if (importance < 0 || importance > 1) {
            throw new IllegalArgumentException("importance must be between 0 and 1");
        }
    }
}

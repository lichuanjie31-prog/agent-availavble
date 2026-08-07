package com.youkeda.assistant.feature.learning.domain.diagnosis;


public record WeaknessAssessment(
        String knowledgePointId,
        String name,
        double score,
        String evidence
) {
}

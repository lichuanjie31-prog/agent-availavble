package com.youkeda.assistant.feature.housing.tool;

public record DimensionScore(
        String name,
        double score,
        double weightedScore,
        String reason) {
}

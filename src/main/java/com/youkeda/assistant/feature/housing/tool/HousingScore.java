package com.youkeda.assistant.feature.housing.tool;

import java.util.List;

/**
 * 单个房源的评分结果。
 */
public record HousingScore(
        String candidateId,
        String candidateName,
        double totalScore,
        List<DimensionScore> dimensions) {
}

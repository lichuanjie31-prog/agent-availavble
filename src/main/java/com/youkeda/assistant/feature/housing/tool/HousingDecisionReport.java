package com.youkeda.assistant.feature.housing.tool;

import java.util.List;

/**
 * 房源决策报告。
 */
public record HousingDecisionReport(
        List<HousingScore> scores,
        String recommendation,
        String riskWarning) {
}

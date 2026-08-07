package com.youkeda.assistant.feature.housing.tool;

/**
 * 房源评分维度。
 */
public record HousingCriterion(
        String name,
        int weight,
        String description) {
}

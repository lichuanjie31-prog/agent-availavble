package com.youkeda.assistant.feature.housing.tool;

import java.math.BigDecimal;
import java.util.List;

/**
 * 房源候选。
 */
public record HousingCandidate(
        String id,
        String name,
        String address,
        BigDecimal rent,
        BigDecimal area,
        String houseType,
        List<String> tags) {
}

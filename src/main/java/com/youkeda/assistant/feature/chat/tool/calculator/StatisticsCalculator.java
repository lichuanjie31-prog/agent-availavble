package com.youkeda.assistant.feature.chat.tool.calculator;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

final class StatisticsCalculator {
    private static final int MAX_VALUES = 1_000;
    private static final MathContext MC = MathContext.DECIMAL128;

    Map<String, Object> calculate(String input) {
        if (input == null || input.isBlank()) throw new CalculationException("EMPTY_VALUES", "数字列表不能为空");
        String[] parts = input.trim().split("[，,\\s]+");
        if (parts.length > MAX_VALUES) throw new CalculationException("TOO_MANY_VALUES", "最多支持1000个数字");
        List<BigDecimal> values = new ArrayList<>();
        try {
            for (String part : parts) if (!part.isBlank()) values.add(new BigDecimal(part));
        } catch (NumberFormatException e) {
            throw new CalculationException("INVALID_NUMBER", "列表中包含无效数字");
        }
        if (values.isEmpty()) throw new CalculationException("EMPTY_VALUES", "数字列表不能为空");
        Collections.sort(values);
        BigDecimal sum = values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal average = sum.divide(BigDecimal.valueOf(values.size()), MC);
        BigDecimal median = values.size() % 2 == 1
                ? values.get(values.size() / 2)
                : values.get(values.size() / 2 - 1).add(values.get(values.size() / 2)).divide(BigDecimal.valueOf(2), MC);
        double mean = average.doubleValue();
        double variance = values.stream().mapToDouble(v -> Math.pow(v.doubleValue() - mean, 2)).average().orElse(0);
        return Map.of(
                "count", values.size(), "sum", clean(sum), "average", clean(average),
                "minimum", clean(values.get(0)), "maximum", clean(values.get(values.size() - 1)),
                "median", clean(median), "populationStandardDeviation", Math.sqrt(variance));
    }

    private String clean(BigDecimal value) { return value.stripTrailingZeros().toPlainString(); }
}

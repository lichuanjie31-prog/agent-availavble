package com.youkeda.assistant.feature.chat.tool.calculator;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Locale;
import java.util.Map;

final class UnitConverter {
    private static final MathContext MC = MathContext.DECIMAL128;
    private static final Map<String, Unit> UNITS = Map.ofEntries(
            unit("mm", "length", "0.001"), unit("cm", "length", "0.01"), unit("m", "length", "1"), unit("km", "length", "1000"),
            unit("mg", "mass", "0.000001"), unit("g", "mass", "0.001"), unit("kg", "mass", "1"), unit("t", "mass", "1000"),
            unit("ml", "volume", "0.001"), unit("l", "volume", "1"),
            unit("s", "time", "1"), unit("min", "time", "60"), unit("h", "time", "3600"), unit("day", "time", "86400"),
            unit("m2", "area", "1"), unit("km2", "area", "1000000"), unit("cm2", "area", "0.0001")
    );

    BigDecimal convert(BigDecimal value, String from, String to) {
        String source = normalize(from);
        String target = normalize(to);
        if (isTemperature(source) || isTemperature(target)) return convertTemperature(value, source, target);
        Unit fromUnit = UNITS.get(source);
        Unit toUnit = UNITS.get(target);
        if (fromUnit == null || toUnit == null) throw new CalculationException("UNSUPPORTED_UNIT", "不支持的单位: " + (fromUnit == null ? from : to));
        if (!fromUnit.category.equals(toUnit.category)) throw new CalculationException("INCOMPATIBLE_UNITS", "不能在不同类型单位之间换算");
        return value.multiply(fromUnit.toBase, MC).divide(toUnit.toBase, MC);
    }

    private BigDecimal convertTemperature(BigDecimal value, String from, String to) {
        if (!isTemperature(from) || !isTemperature(to)) throw new CalculationException("INCOMPATIBLE_UNITS", "温度只能与温度单位换算");
        if (from.equals(to)) return value;
        BigDecimal celsius = switch (from) {
            case "c" -> value;
            case "f" -> value.subtract(BigDecimal.valueOf(32), MC).multiply(BigDecimal.valueOf(5), MC).divide(BigDecimal.valueOf(9), MC);
            case "k" -> value.subtract(new BigDecimal("273.15"), MC);
            default -> throw new CalculationException("UNSUPPORTED_UNIT", "不支持的温度单位");
        };
        return switch (to) {
            case "c" -> celsius;
            case "f" -> celsius.multiply(BigDecimal.valueOf(9), MC).divide(BigDecimal.valueOf(5), MC).add(BigDecimal.valueOf(32), MC);
            case "k" -> celsius.add(new BigDecimal("273.15"), MC);
            default -> throw new CalculationException("UNSUPPORTED_UNIT", "不支持的温度单位");
        };
    }

    private boolean isTemperature(String unit) { return unit.equals("c") || unit.equals("f") || unit.equals("k"); }
    private String normalize(String unit) {
        if (unit == null || unit.isBlank()) throw new CalculationException("EMPTY_UNIT", "单位不能为空");
        return unit.trim().toLowerCase(Locale.ROOT)
                .replace("°", "").replace("℃", "c").replace("℉", "f")
                .replace("平方米", "m2").replace("平方千米", "km2").replace("平方厘米", "cm2")
                .replace("千米", "km").replace("公里", "km").replace("厘米", "cm").replace("毫米", "mm").replace("米", "m")
                .replace("千克", "kg").replace("公斤", "kg").replace("克", "g").replace("吨", "t")
                .replace("毫升", "ml").replace("升", "l")
                .replace("分钟", "min").replace("小时", "h").replace("天", "day").replace("秒", "s");
    }

    private static Map.Entry<String, Unit> unit(String symbol, String category, String factor) {
        return Map.entry(symbol, new Unit(category, new BigDecimal(factor)));
    }
    private record Unit(String category, BigDecimal toBase) {}
}

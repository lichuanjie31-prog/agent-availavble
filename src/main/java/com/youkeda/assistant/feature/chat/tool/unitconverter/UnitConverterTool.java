package com.youkeda.assistant.feature.chat.tool.unitconverter;

import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.Set;

/**
 * 单位转换工具
 * 支持长度、重量、温度三类基本单位转换
 */
@Component
@ToolBean
public final class UnitConverterTool {

    // 长度单位到米的换算因子
    private static final Map<String, Double> LENGTH_TO_METER = Map.of(
            "m", 1.0,
            "km", 1000.0,
            "cm", 0.01,
            "mm", 0.001,
            "in", 0.0254,
            "ft", 0.3048,
            "yd", 0.9144,
            "mi", 1609.344
    );

    // 重量单位到克的换算因子
    private static final Map<String, Double> WEIGHT_TO_GRAM = Map.of(
            "g", 1.0,
            "kg", 1000.0,
            "mg", 0.001,
            "t", 1_000_000.0,
            "lb", 453.59237 //磅
    );

    //温度
    private static final Set<String> TEMPERATURE_UNITS = Set.of("c", "f", "k");

    @Tool("单位转换工具。当用户需要进行长度、重量或温度单位转换时调用此工具。")
    public String convert(
            @P("待转换的数值") double value,
            @P("原始单位") String fromUnit,
            @P("目标单位") String toUnit,
            @P("转换类别，可选 length（长度）、weight（重量）、temperature（温度）") String category) {

        String from = fromUnit.toLowerCase().trim();
        String to = toUnit.toLowerCase().trim();
        String cat = category.toLowerCase().trim();

        if (from.isBlank() || to.isBlank() || cat.isBlank()) {
            return "错误：from_unit、to_unit 和 category 均不能为空";
        }

        try {
            double result = switch (cat) { //只能选择一种类型
                case "length" -> convertByFactor(value, from, to, LENGTH_TO_METER);
                case "weight" -> convertByFactor(value, from, to, WEIGHT_TO_GRAM);
                case "temperature" -> convertTemperature(value, from, to);
                default -> throw new IllegalArgumentException("不支持的转换类别: " + category);
            };

            return String.format("{\"value\":%s,\"from_unit\":\"%s\",\"to_unit\":\"%s\",\"result\":%s,\"category\":\"%s\"}",
                    value, from, to, round(result), cat);

        } catch (IllegalArgumentException e) {
            return "错误：" + e.getMessage();
        } catch (Exception e) {
            return "错误：单位转换失败，" + e.getMessage();
        }
    }

    //长度/重量单位转换的计算
    private double convertByFactor(double value, String from, String to, Map<String, Double> factors) {
        Double fromFactor = factors.get(from);
        Double toFactor = factors.get(to);
        if (fromFactor == null || toFactor == null) {
            throw new IllegalArgumentException("不支持的单位: " + from + " 或 " + to);
        }
        return value * fromFactor / toFactor;
    }

    //温度单位转换
    private double convertTemperature(double value, String from, String to) {
        if (!TEMPERATURE_UNITS.contains(from) || !TEMPERATURE_UNITS.contains(to)) {
            throw new IllegalArgumentException("不支持的温度单位: " + from + " 或 " + to);
        }
        if (from.equals(to)) { //要转换的单位和原单位一样，直接返回
            return value;
        }

        //转换到摄氏度
        double celsius = switch (from) {
            case "c" -> value; //摄氏度
            case "f" -> (value - 32) * 5 / 9; //华氏度
            case "k" -> value - 273.15; //开尔文
            default -> throw new IllegalArgumentException("未知温度单位: " + from);
        };
        //转换到目标单位
        return switch (to) {
            case "c" -> celsius;
            case "f" -> celsius * 9 / 5 + 32;
            case "k" -> celsius + 273.15;
            default -> throw new IllegalArgumentException("未知温度单位: " + to);
        };
    }

    //保留四位小数
    private double round(double value) {
        return new BigDecimal(value).setScale(4, RoundingMode.HALF_UP).doubleValue();
    }
}

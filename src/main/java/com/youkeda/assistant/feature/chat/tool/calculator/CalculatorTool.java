package com.youkeda.assistant.feature.chat.tool.calculator;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Map;

@Component
@ToolBean
public final class CalculatorTool {
    private static final Logger log = LoggerFactory.getLogger(CalculatorTool.class);
    private static final MathContext MC = MathContext.DECIMAL128;
    private final ObjectMapper objectMapper;
    private final ExpressionCalculator expressions = new ExpressionCalculator();
    private final UnitConverter units = new UnitConverter();
    private final StatisticsCalculator statistics = new StatisticsCalculator();

    public CalculatorTool(ObjectMapper objectMapper) { this.objectMapper = objectMapper; }

    @Tool("安全计算数学表达式，支持 +、-、*、/、%、^、括号、pi、e，以及 sqrt、abs、sin、cos、tan、ln、log10、floor、ceil、round 函数。用于需要精确数学计算的请求；不用于汇率、股价等实时数据。")
    public String calculateExpression(
            @P("数学表达式，例如 12.5*(8-3)、sqrt(144)、2^10。三角函数参数使用弧度") String expression) {
        try {
            double value = expressions.evaluate(expression);
            return json(CalculatorResult.ok(Map.of("expression", expression, "result", formatDouble(value))));
        } catch (CalculationException e) { return error(e); }
        catch (Exception e) { log.error("表达式计算失败", e); return json(CalculatorResult.error("CALCULATION_FAILED", "表达式计算失败")); }
    }

    @Tool("计算一个数值的百分比。例如求1200的15%时，value传1200，percent传15。")
    public String calculatePercentage(
            @P("基础数值，例如1200") String value,
            @P("百分比数值，例如15表示15%") String percent) {
        try {
            BigDecimal base = decimal(value, "基础数值");
            BigDecimal rate = decimal(percent, "百分比");
            BigDecimal result = base.multiply(rate, MC).divide(BigDecimal.valueOf(100), MC);
            return json(CalculatorResult.ok(Map.of("value", clean(base), "percent", clean(rate), "result", clean(result))));
        } catch (CalculationException e) { return error(e); }
    }

    @Tool("在同类型单位之间进行本地换算。支持长度mm/cm/m/km、质量mg/g/kg/t、容量ml/l、时间s/min/h/day、面积cm2/m2/km2、温度C/F/K及常见中文名称。")
    public String convertMeasurementUnit(
            @P("需要换算的数值") String value,
            @P("原单位，例如 km、kg、°C、小时") String fromUnit,
            @P("目标单位，例如 m、g、°F、分钟") String toUnit) {
        try {
            BigDecimal input = decimal(value, "换算数值");
            BigDecimal result = units.convert(input, fromUnit, toUnit);
            return json(CalculatorResult.ok(Map.of("value", clean(input), "fromUnit", fromUnit, "toUnit", toUnit, "result", clean(result))));
        } catch (CalculationException e) { return error(e); }
    }

    @Tool("计算一组数字的数量、总和、平均数、最小值、最大值、中位数和总体标准差。")
    public String calculateNumberStatistics(
            @P("数字列表，使用逗号或空格分隔，例如 1,2,3,4；最多1000个数字") String values) {
        try { return json(CalculatorResult.ok(statistics.calculate(values))); }
        catch (CalculationException e) { return error(e); }
    }

    private BigDecimal decimal(String value, String label) {
        if (value == null || value.isBlank()) throw new CalculationException("EMPTY_NUMBER", label + "不能为空");
        if (value.length() > 200) throw new CalculationException("NUMBER_TOO_LONG", label + "过长");
        try { return new BigDecimal(value.trim()); }
        catch (NumberFormatException e) { throw new CalculationException("INVALID_NUMBER", label + "格式错误"); }
    }
    private String error(CalculationException e) { return json(CalculatorResult.error(e.code(), e.getMessage())); }
    private String json(CalculatorResult result) {
        try { return objectMapper.writeValueAsString(result); }
        catch (Exception e) { throw new IllegalStateException("计算结果序列化失败", e); }
    }
    private String clean(BigDecimal value) { return value.stripTrailingZeros().toPlainString(); }
    private String formatDouble(double value) { return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString(); }
}

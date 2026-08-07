package com.youkeda.assistant.feature.chat.tool.calculator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CalculatorToolTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private CalculatorTool tool;

    @BeforeEach
    void setUp() { tool = new CalculatorTool(mapper); }

    @Test
    void calculatesExpressionWithPrecedenceFunctionsAndPower() throws Exception {
        assertSuccessResult(tool.calculateExpression("12.5 * (8 - 3)"), "62.5");
        assertSuccessResult(tool.calculateExpression("sqrt(144) + 2^3"), "20");
    }

    @Test
    void rejectsUnsafeOrInvalidExpressions() throws Exception {
        assertError(tool.calculateExpression("1 / 0"), "DIVISION_BY_ZERO");
        assertError(tool.calculateExpression("system('dir')"), "INVALID_EXPRESSION");
        assertError(tool.calculateExpression("unknown(1)"), "UNKNOWN_FUNCTION");
    }

    @Test
    void calculatesPercentageWithDecimalPrecision() throws Exception {
        JsonNode root = mapper.readTree(tool.calculatePercentage("1200", "15"));
        assertThat(root.path("success").asBoolean()).isTrue();
        assertThat(root.path("data").path("result").asText()).isEqualTo("180");
    }

    @Test
    void convertsCompatibleUnitsAndTemperature() throws Exception {
        assertConversion("1.5", "km", "m", "1500");
        assertConversion("0", "°C", "°F", "32");
        assertConversion("2", "小时", "分钟", "120");
        assertError(tool.convertMeasurementUnit("1", "kg", "m"), "INCOMPATIBLE_UNITS");
    }

    @Test
    void calculatesStatistics() throws Exception {
        JsonNode root = mapper.readTree(tool.calculateNumberStatistics("1, 2, 3, 4"));
        JsonNode data = root.path("data");
        assertThat(data.path("count").asInt()).isEqualTo(4);
        assertThat(data.path("sum").asText()).isEqualTo("10");
        assertThat(data.path("average").asText()).isEqualTo("2.5");
        assertThat(data.path("median").asText()).isEqualTo("2.5");
    }

    private void assertSuccessResult(String json, String expected) throws Exception {
        JsonNode root = mapper.readTree(json);
        assertThat(root.path("success").asBoolean()).isTrue();
        assertThat(root.path("data").path("result").asText()).isEqualTo(expected);
    }

    private void assertConversion(String value, String from, String to, String expected) throws Exception {
        JsonNode root = mapper.readTree(tool.convertMeasurementUnit(value, from, to));
        assertThat(root.path("success").asBoolean()).isTrue();
        assertThat(root.path("data").path("result").asText()).isEqualTo(expected);
    }

    private void assertError(String json, String code) throws Exception {
        JsonNode root = mapper.readTree(json);
        assertThat(root.path("success").asBoolean()).isFalse();
        assertThat(root.path("errorCode").asText()).isEqualTo(code);
    }
}

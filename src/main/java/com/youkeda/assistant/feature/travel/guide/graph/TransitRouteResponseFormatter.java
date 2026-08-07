package com.youkeda.assistant.feature.travel.guide.graph;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** 将路线工具的结构化结果转换为适合微信阅读的文本。 */
final class TransitRouteResponseFormatter {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private TransitRouteResponseFormatter() {
    }

    static String format(String routeResult) {
        try {
            JsonNode root = OBJECT_MAPPER.readTree(routeResult);
            if (!root.isObject()) return titled(routeResult);
            String message = root.path("message").asText("");
            if (!message.isBlank()) return titled(message);
            StringBuilder output = new StringBuilder("【交通路线】\n");
            appendText(output, "起点", root.path("origin").asText(""));
            appendText(output, "终点", root.path("destination").asText(""));
            JsonNode plans = root.path("路线方案");
            int planCount = Math.min(plans.isArray() ? plans.size() : 0, 3);
            for (int index = 0; index < planCount; index++) {
                appendPlan(output, plans.get(index), index + 1);
            }
            return output.toString().trim();
        } catch (Exception ignored) {
            return titled(routeResult);
        }
    }

    private static void appendPlan(StringBuilder output, JsonNode plan, int fallbackIndex) {
        output.append("\n\n方案 ").append(plan.path("方案").asInt(fallbackIndex)).append('\n');
        appendText(output, "预计时间", plan.path("总耗时").asText(""));
        appendText(output, "预计费用", plan.path("预估费用").asText(""));
        appendText(output, "总距离", plan.path("总距离").asText(""));
        appendText(output, "步行距离", plan.path("步行距离").asText(""));
        JsonNode steps = plan.path("换乘步骤");
        if (!steps.isArray()) return;
        for (JsonNode step : steps) {
            String type = step.path("type").asText("");
            if ("步行".equals(type)) {
                output.append("\n🚶 步行 ").append(step.path("distance").asText(""));
                continue;
            }
            output.append("\n🚌 ").append(step.path("line").asText(type));
            String from = step.path("from").asText("");
            String to = step.path("to").asText("");
            if (!from.isBlank() || !to.isBlank()) {
                output.append("：").append(from).append(" → ").append(to);
            }
        }
    }

    private static void appendText(StringBuilder output, String label, String value) {
        if (!value.isBlank()) output.append('\n').append(label).append("：").append(value);
    }

    private static String titled(String value) {
        return "【交通路线】\n" + value;
    }
}

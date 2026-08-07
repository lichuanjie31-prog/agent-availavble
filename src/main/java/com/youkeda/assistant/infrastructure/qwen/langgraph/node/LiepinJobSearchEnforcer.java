package com.youkeda.assistant.infrastructure.qwen.langgraph.node;

import com.youkeda.assistant.infrastructure.qwen.langgraph.AgentState;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.internal.Json;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 求职 Skill 命中后，保证真实搜索至少执行一次。 */
final class LiepinJobSearchEnforcer {

    private static final String SKILL_ID = "career-job-matching";
    private static final String SEARCH_TOOL = "searchLiepinJobs";
    private static final Pattern LIMIT_PATTERN = Pattern.compile("(\\d{1,2})\\s*个");
    private static final List<String> CITIES = List.of(
            "北京", "上海", "深圳", "广州", "杭州", "南京", "苏州", "成都", "武汉",
            "西安", "重庆", "天津", "长沙", "郑州", "合肥", "厦门", "青岛", "宁波");

    private LiepinJobSearchEnforcer() {
    }

    static AiMessage forceSearchCall(String skillId, AgentState state, AiMessage candidate) {
        if (!SKILL_ID.equals(skillId) || candidate.hasToolExecutionRequests()
                || executed(state)) {
            return candidate;
        }
        Map<String, Object> arguments = new LinkedHashMap<>();
        arguments.put("keyword", keyword(state.currentQuery()));
        arguments.put("city", city(state.currentQuery()));
        arguments.put("limit", limit(state.currentQuery()));
        ToolExecutionRequest request = ToolExecutionRequest.builder()
                .id("liepin-search-" + state.turnId() + "-" + state.iterationCount())
                .name(SEARCH_TOOL)
                .arguments(Json.toJson(arguments))
                .build();
        return AiMessage.from(request);
    }

    private static String keyword(String query) {
        String normalized = query == null ? "" : query.toLowerCase(Locale.ROOT);
        if (normalized.contains("java") || normalized.contains("spring")) {
            return normalized.contains("agent") || normalized.contains("langchain")
                    ? "Java AI Agent" : "Java 后端";
        }
        if (normalized.contains("python")) return "Python 开发";
        if (normalized.contains("前端") || normalized.contains("vue")
                || normalized.contains("react")) return "前端开发";
        if (normalized.contains("测试")) return "软件测试";
        if (normalized.contains("运维") || normalized.contains("devops")) return "DevOps 运维";
        if (normalized.contains("算法") || normalized.contains("机器学习")) return "算法工程师";
        if (normalized.contains("产品")) return "产品经理";
        return "软件工程师";
    }

    private static String city(String query) {
        if (query == null) return "";
        return CITIES.stream().filter(query::contains).findFirst().orElse("");
    }

    private static int limit(String query) {
        if (query == null) return 10;
        Matcher matcher = LIMIT_PATTERN.matcher(query);
        if (matcher.find()) return Math.min(20, Math.max(1, Integer.parseInt(matcher.group(1))));
        if (query.contains("五个") || query.contains("五份")) return 5;
        return 10;
    }

    private static boolean executed(AgentState state) {
        return state.executedToolSignatures().stream()
                .anyMatch(signature -> signature.startsWith(SEARCH_TOOL + ":"));
    }
}

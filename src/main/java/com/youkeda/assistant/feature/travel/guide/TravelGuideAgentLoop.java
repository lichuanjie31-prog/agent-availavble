package com.youkeda.assistant.feature.travel.guide;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentDirective;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentEvent;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoop;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopContext;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopResult;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopStatus;
import com.youkeda.assistant.platform.agent.workflow.contract.WorkflowTraceMetadata;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentGraph;
import com.youkeda.assistant.platform.agent.workflow.engine.AgentGraphRunner;
import com.youkeda.assistant.feature.chat.tool.search.WebSearchTool;
import com.youkeda.assistant.feature.travel.didi.TransitRouteTool;
import com.youkeda.assistant.feature.chat.tool.weather.WeatherTool;
import com.youkeda.assistant.feature.travel.guide.domain.TravelGuideState;
import com.youkeda.assistant.feature.travel.guide.graph.TravelGuideGraphDefinition;
import dev.langchain4j.model.chat.ChatLanguageModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 旅行攻略兼容入口，由全局状态图运行时执行。
 */
@Deprecated(forRemoval = true)
public class TravelGuideAgentLoop implements AgentLoop {

    private static final Logger log = LoggerFactory.getLogger(TravelGuideAgentLoop.class);

    private final AgentGraph<TravelGuideState> graph;
    private final AgentGraphRunner runner;

    public TravelGuideAgentLoop(
            WebSearchTool webSearchTool,
            WeatherTool weatherTool,
            TransitRouteTool transitRouteTool,
            TravelGuideProperties properties,
            ObjectProvider<ChatLanguageModel> chatModelProvider,
            AgentGraphRunner runner) {
        ChatLanguageModel chatModel = chatModelProvider.getIfAvailable();
        if (chatModel == null) {
            log.warn("ChatLanguageModel 不可用，攻略将使用模板格式化（无 LLM 润色）");
        }
        graph = TravelGuideGraphDefinition.create(
                webSearchTool, weatherTool, transitRouteTool,
                properties, chatModel);
        this.runner = Objects.requireNonNull(runner, "runner must not be null");
    }

    @Override
    public String id() {
        return TravelGuideGraphDefinition.ID;
    }

    @Override
    public boolean supports(String text) {
        if (text == null) return false;
        String t = text.toLowerCase(java.util.Locale.ROOT);
        // 交通出行
        if (containsAny(t, "机票", "火车票", "航班", "高铁", "动车", "车票")) return true;
        // 旅游相关
        if (containsAny(t, "旅游", "攻略", "行程", "景点", "门票", "怎么去", "路线")) return true;
        if (containsAny(t, "旅行", "出游", "自由行", "周末游", "怎么玩", "值得去")) return true;
        if (containsAny(t, "酒店", "住宿")
                && containsAny(t, "旅行", "旅游", "行程", "景点", "目的地")) return true;
        if (t.matches(".*(去|到|前往)[\\u4e00-\\u9fa5]{2,}(玩|旅游|旅行|出游).*")) return true;
        // 带"到/去"的出行请求（如"杭州到上海"）
        if (t.matches(".*[\\u4e00-\\u9fa5]+(到|去)[\\u4e00-\\u9fa5]+.*")
                && containsAny(t, "查", "订", "买", "票", "航班", "车")) return true;
        return false;
    }

    private static boolean containsAny(String text, String... keywords) {
        for (String kw : keywords) {
            if (text.contains(kw)) return true;
        }
        return false;
    }

    @Override
    public AgentLoopResult execute(AgentLoopContext context) {
        // === 补全阶段 ===

        String input = context.input();
        if (input == null || input.isBlank()) {
            return AgentLoopResult.paused(
                    "请告诉我你想去哪里旅游，例如：\n" +
                    "• 帮我规划一下去北京三天的行程\n" +
                    "• 故宫门票多少钱\n" +
                    "• 从天安门怎么去故宫\n" +
                    "• 杭州有什么好吃的",
                    context.attributes());
        }

        if (isVagueQuery(input)) {
            return AgentLoopResult.paused(
                    "请提供更具体的旅游信息，例如：\n" +
                    "• 目的地和出发地\n" +
                    "• 出行天数\n" +
                    "• 想了解的景点或美食",
                    context.attributes());
        }

        log.info("旅游攻略查询开始，input={}", input);
        try {
            TravelGuideState initialState = TravelGuideState.from(input, "", null);
            String correlationKey = context.attribute("conversationKey", String.class)
                    .orElse("travel-guide");
            var result = runner.run(
                    graph,
                    UUID.randomUUID().toString(),
                    AgentEvent.userMessage(correlationKey, input, context.attributes()),
                    initialState);
            if (result.directive() == AgentDirective.COMPLETE) {
                TravelGuideState state = result.state();
                int toolCalls = Math.max(1, state.searchAttempts());
                int modelCalls = state.intent() == TravelIntentType.TRANSIT_QUERY ? 0 : 1;
                return new AgentLoopResult(AgentLoopStatus.COMPLETED, result.output(),
                        WorkflowTraceMetadata.of(result.executedSteps(), modelCalls,
                                toolCalls, traceTools(state)));
            }
            return AgentLoopResult.failed(result.output());
        } catch (Exception e) {
            log.error("旅游攻略执行异常: input={}", truncate(input, 60), e);
            return AgentLoopResult.failed("查询旅游信息时遇到问题，请稍后重试：" + e.getMessage());
        }
    }

    private static String traceTools(TravelGuideState state) {
        if (state.intent() == TravelIntentType.TRANSIT_QUERY) return "planTransitRoute";
        if (state.intent() != TravelIntentType.TRIP_PLANNING) return "searchWeb";
        return state.searchAttempts() >= 3 ? "searchWeb,getWeather" : "searchWeb";
    }

    /**
     * 判断是否为模糊查询（只有关键词没有具体内容）。
     */
    private static boolean isVagueQuery(String text) {
        String t = text.trim();
        // 纯关键词，不超过 4 个字，且没有具体目的地/交通信息
        if (t.length() > 4) return false;
        return !t.matches(".*[到去往飞城市景点公园].*");
    }

    private static String truncate(String text, int maxLen) {
        if (text == null) return "";
        text = text.replace("\n", " ").trim();
        return text.length() > maxLen ? text.substring(0, maxLen) + "..." : text;
    }
}

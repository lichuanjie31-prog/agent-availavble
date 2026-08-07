package com.youkeda.assistant.feature.travel.guide;

import com.youkeda.assistant.feature.chat.tool.search.WebSearchTool;
import com.youkeda.assistant.feature.chat.tool.weather.WeatherTool;
import com.youkeda.assistant.feature.travel.didi.TransitRouteTool;
import com.youkeda.assistant.feature.travel.guide.domain.TravelGuideState;
import com.youkeda.assistant.feature.travel.guide.graph.TravelGuideGraphDefinition;
import com.youkeda.assistant.feature.travel.guide.graph.TravelGuideGraphNodes;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import com.youkeda.assistant.platform.agent.model.RunContext;
import com.youkeda.assistant.platform.agent.runtime.AgentDefinition;
import com.youkeda.assistant.platform.agent.runtime.AgentState;
import com.youkeda.assistant.platform.agent.runtime.RuntimeServices;
import com.youkeda.assistant.platform.agent.runtime.StepBudget;
import com.youkeda.assistant.platform.agent.runtime.internal.AgentRuntimeHandler;
import com.youkeda.assistant.platform.agent.runtime.internal.RuntimeExecution;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentDirective;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentEvent;
import com.youkeda.assistant.platform.agent.workflow.engine.AgentGraphRunner;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentGraph;
import com.youkeda.assistant.platform.tool.ToolExecutor;
import dev.langchain4j.model.chat.ChatLanguageModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 旅行攻略统一 Handler — 直接调用领域 Graph，不再经过 AgentLoopRuntimeAdapter。
 */
@Component
public final class TravelGuideHandler implements AgentRuntimeHandler {
    private static final Logger log = LoggerFactory.getLogger(TravelGuideHandler.class);

    private final AgentGraph<TravelGuideState> graph;
    private final AgentGraphRunner runner;
    private final ToolExecutor toolExecutor;

    public TravelGuideHandler(
            WebSearchTool webSearchTool,
            WeatherTool weatherTool,
            TransitRouteTool transitRouteTool,
            TravelGuideProperties properties,
            ObjectProvider<ChatLanguageModel> chatModelProvider,
            AgentGraphRunner runner,
            ToolExecutor toolExecutor) {
        ChatLanguageModel chatModel = chatModelProvider.getIfAvailable();
        if (chatModel == null) {
            log.warn("ChatLanguageModel 不可用，攻略将使用模板格式化（无 LLM 润色）");
        }
        this.graph = TravelGuideGraphDefinition.create(
                webSearchTool, weatherTool, transitRouteTool, properties, chatModel);
        this.runner = Objects.requireNonNull(runner, "runner must not be null");
        this.toolExecutor = Objects.requireNonNull(toolExecutor, "toolExecutor must not be null");
    }

    @Override
    public String agentId() {
        return TravelGuideGraphDefinition.ID;
    }

    @Override
    public RuntimeExecution run(AgentDefinition definition, AgentRequest request, RunContext context) {
        String input = request.text();
        // --- 补全 ---
        if (input == null || input.isBlank()) {
            return paused(definition, request, context,
                    "请告诉我你想去哪里旅游，例如：\n• 帮我规划一下去北京三天的行程\n• 故宫门票多少钱");
        }
        if (isVagueQuery(input)) {
            return paused(definition, request, context,
                    "请提供更具体的旅游信息，例如：\n• 目的地和出发地\n• 出行天数");
        }

        StepBudget budget = new StepBudget(
                definition.maxSteps(), definition.maxSteps() * 2, definition.maxSteps(), 2);
        RuntimeServices services = new RuntimeServices(
                toolExecutor, budget, context, definition.agentId(),
                request.attributes().getOrDefault("intent", "travel-guide").toString());

//        log.info("旅游攻略查询开始，input={}", input);
        try {
            TravelGuideState initialState = TravelGuideState.from(input, "", null);
            String correlationKey = request.userId();
            var result = runner.run(
                    graph,
                    UUID.randomUUID().toString(),
                    AgentEvent.userMessage(correlationKey, input, request.attributes()),
                    initialState);

            if (result.directive() == AgentDirective.COMPLETE) {
                TravelGuideState state = result.state();
                int toolCalls = Math.max(1, state.searchAttempts());
                int modelCalls = state.intent() == TravelIntentType.TRANSIT_QUERY ? 0 : 1;
                int steps = result.executedSteps();

                AgentResult agentResult = new AgentResult.TextResult(result.output());
                AgentState agentState = new AgentState(
                        context.runId(), definition.agentId(), request.userId(),
                        request.conversationId(), steps, context.runId() + ":" + steps,
                        AgentState.RunStatus.COMPLETED,
                        request.content(), List.of(), selectedSkill(definition),
                        definition.defaultTools(), null, Map.of(), agentResult,
                        context.startedAt());

                return new RuntimeExecution(agentState, agentResult, modelCalls, toolCalls,
                        "COMPLETED");
            }
            return failedExecution(definition, request, context, result.output());
        } catch (Exception e) {
            log.error("旅游攻略执行异常: input={}", truncate(input, 60), e);
            return failedExecution(definition, request, context,
                    "查询旅游信息时遇到问题，请稍后重试。");
        }
    }

    private static RuntimeExecution paused(AgentDefinition definition, AgentRequest request,
                                           RunContext context, String prompt) {
        AgentResult result = new AgentResult.MissingInformationResult(prompt, Set.of());
        AgentState state = new AgentState(context.runId(), definition.agentId(), request.userId(),
                request.conversationId(), 0, context.runId() + ":0",
                AgentState.RunStatus.WAITING_INPUT,
                request.content(), List.of(), selectedSkill(definition), definition.defaultTools(),
                new com.youkeda.assistant.platform.agent.runtime.PendingAction.MissingInformation(
                        prompt, Set.of()),
                Map.of(), result, context.startedAt());
        return new RuntimeExecution(state, result, 0, 0, "PAUSED");
    }

    private static RuntimeExecution failedExecution(AgentDefinition definition, AgentRequest request,
                                                    RunContext context, String message) {
        AgentResult result = new AgentResult.ErrorResult(
                AgentResult.ErrorCode.INTERNAL_ERROR, message, true);
        AgentState state = new AgentState(context.runId(), definition.agentId(), request.userId(),
                request.conversationId(), 1, context.runId() + ":1",
                AgentState.RunStatus.FAILED,
                request.content(), List.of(), selectedSkill(definition), definition.defaultTools(), null,
                Map.of(), result, context.startedAt());
        return new RuntimeExecution(state, result, 0, 0, "FAILED");
    }

    private static String selectedSkill(AgentDefinition definition) {
        return definition.allowedSkills().size() == 1
                ? definition.allowedSkills().iterator().next() : "";
    }

    private static boolean isVagueQuery(String text) {
        String t = text.trim();
        if (t.length() > 4) return false;
        return !t.matches(".*[到去往飞城市景点公园].*");
    }

    private static String truncate(String text, int maxLen) {
        if (text == null) return "";
        text = text.replace("\n", " ").trim();
        return text.length() > maxLen ? text.substring(0, maxLen) + "..." : text;
    }
}

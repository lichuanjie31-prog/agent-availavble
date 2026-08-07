package com.youkeda.assistant.feature.housing;

import com.youkeda.assistant.feature.chat.tool.search.WebSearchTool;
import com.youkeda.assistant.feature.housing.graph.HousingDecisionGraphDefinition;
import com.youkeda.assistant.feature.housing.node.*;
import com.youkeda.assistant.feature.housing.service.HousingDataService;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 住房决策统一 Handler — 直接调用领域 Graph，不再经过 AgentLoopRuntimeAdapter。
 *
 * <p>显式区分买房/租房，防止"我想在杭州买房"被误识别为租房搜索。
 */
@Component
public final class HousingDecisionHandler implements AgentRuntimeHandler {
    private static final Logger log = LoggerFactory.getLogger(HousingDecisionHandler.class);

    private final AgentGraph<HousingDecisionState> graph;
    private final AgentGraphRunner runner;
    private final HousingDataService housingDataService;
    private final ToolExecutor toolExecutor;

    public HousingDecisionHandler(
            ParseInputNode parse,
            CollectSurroundingNode surrounding,
            CollectTransitNode transit,
            ScoreCandidateNode score,
            GenerateReportNode report,
            WebSearchTool webSearchTool,
            HousingDecisionProperties properties,
            AgentGraphRunner runner,
            HousingDataService housingDataService,
            ToolExecutor toolExecutor) {
        this.graph = HousingDecisionGraphDefinition.create(
                parse, surrounding, transit, score, report, webSearchTool, properties);
        this.runner = Objects.requireNonNull(runner, "runner must not be null");
        this.housingDataService = Objects.requireNonNull(
                housingDataService, "housingDataService must not be null");
        this.toolExecutor = Objects.requireNonNull(toolExecutor, "toolExecutor must not be null");
    }

    @Override
    public String agentId() {
        return HousingDecisionGraphDefinition.ID;
    }

    @Override
    public RuntimeExecution run(AgentDefinition definition, AgentRequest request, RunContext context) {
        String input = request.text();

        // --- 补全 ---
        if (input == null || input.isBlank()) {
            return paused(definition, request, context,
                    "请描述您的租房或购房需求，例如：\n"
                    + "- 公司在西湖区黄龙万科，预算 5000 以内，找附近两居室\n"
                    + "- 北京海淀 4000 左右一居室，通勤到中关村不超过 40 分钟");
        }
        if (isVagueQuery(input)) {
            return paused(definition, request, context,
                    "您提到了租房/买房，请提供更具体的信息，例如：\n"
                    + "- 意向城市或区域\n- 预算范围\n- 目标地址（公司/学校）\n- 意向房源");
        }

        StepBudget budget = new StepBudget(
                definition.maxSteps(), definition.maxSteps(), definition.maxSteps() * 2, 2);
        RuntimeServices services = new RuntimeServices(
                toolExecutor, budget, context, definition.agentId(),
                request.attributes().getOrDefault("intent", "housing-decision").toString());

        try {
            housingDataService.beginTrace();
            HousingDecisionState initial = HousingDecisionState.create(input, request.attributes());

            // 显式识别买房/租房意图，设置到 state
            HousingPurpose purpose = detectPurpose(input);
            initial.setOutput(purpose.name()); // 暂存 purpose 到 output 字段供节点使用

            var result = runner.run(
                    graph,
                    UUID.randomUUID().toString(),
                    AgentEvent.userMessage(request.userId(), input, request.attributes()),
                    initial);

            if (result.directive() == AgentDirective.COMPLETE) {
                HousingDecisionState state = result.state();
                HousingDataService.TraceSnapshot dataTrace = housingDataService.takeTrace();
                int toolCalls = dataTrace.toolCalls();
                int steps = result.executedSteps();

                AgentResult agentResult = new AgentResult.TextResult(result.output());
                AgentState agentState = new AgentState(
                        context.runId(), definition.agentId(), request.userId(),
                        request.conversationId(), steps, context.runId() + ":" + steps,
                        AgentState.RunStatus.COMPLETED,
                        request.content(), List.of(), selectedSkill(definition),
                        definition.defaultTools(), null, Map.of(), agentResult,
                        context.startedAt());

                return new RuntimeExecution(agentState, agentResult, 0, toolCalls,
                        "COMPLETED");
            }
            housingDataService.takeTrace();
            if (result.directive() == AgentDirective.WAIT_INPUT) {
                return paused(definition, request, context, result.output());
            }
            return failedExecution(definition, request, context, result.output());
        } catch (Exception e) {
            housingDataService.takeTrace();
            log.error("住房决策执行异常: input={}", truncate(input, 60), e);
            return failedExecution(definition, request, context,
                    "暂时无法处理您的租房/购房请求，请稍后重试。");
        }
    }

    /**
     * 显式检测住房目的：买房(BUY)还是租房(RENT)。
     * 仅当明确识别到买房关键词时才返回 BUY，否则默认为 RENT。
     */
    static HousingPurpose detectPurpose(String input) {
        if (input == null) return HousingPurpose.UNKNOWN;
        if (input.contains("买房") || input.contains("购房")
                || input.contains("新房") || input.contains("二手房")
                || input.contains("房价") || input.contains("首付")
                || input.contains("房贷") || input.contains("学区房")) {
            return HousingPurpose.BUY;
        }
        if (input.contains("租房") || input.contains("租房子")
                || input.contains("合租") || input.contains("整租")
                || input.contains("月租") || input.contains("租金")) {
            return HousingPurpose.RENT;
        }
        return HousingPurpose.UNKNOWN;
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
        if (t.length() > 6) return false;
        return !t.matches(".*[\\d元平号路区街城].*");
    }

    private static String truncate(String text, int maxLen) {
        if (text == null) return "";
        text = text.replace("\n", " ").trim();
        return text.length() > maxLen ? text.substring(0, maxLen) + "..." : text;
    }
}

package com.youkeda.assistant.feature.housing;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentDirective;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentEvent;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoop;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopContext;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopResult;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopStatus;
import com.youkeda.assistant.platform.agent.workflow.contract.WorkflowTraceMetadata;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentGraph;
import com.youkeda.assistant.feature.housing.graph.HousingDecisionGraphDefinition;
import com.youkeda.assistant.feature.housing.node.CollectSurroundingNode;
import com.youkeda.assistant.feature.housing.node.CollectTransitNode;
import com.youkeda.assistant.feature.housing.node.GenerateReportNode;
import com.youkeda.assistant.feature.housing.node.ParseInputNode;
import com.youkeda.assistant.feature.housing.node.ScoreCandidateNode;
import com.youkeda.assistant.feature.housing.service.HousingDataService;
import com.youkeda.assistant.platform.agent.workflow.engine.AgentGraphRunner;
import com.youkeda.assistant.feature.chat.tool.search.WebSearchTool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 住房决策 AgentLoop — 信息补全 + Graph 执行 + 降级处理。
 *
 * <p>职责：
 * <ol>
 *   <li>补全：空白/过短的输入直接引导用户补充信息</li>
 *   <li>执行：运行 HousingDecisionGraph</li>
 *   <li>降级：Graph 异常时返回友好提示</li>
 * </ol>
 */
@Deprecated(forRemoval = true)
public final class HousingDecisionAgentLoop implements AgentLoop {

    private static final Logger log = LoggerFactory.getLogger(HousingDecisionAgentLoop.class);

    private final AgentGraph<HousingDecisionState> graph;
    private final AgentGraphRunner runner;
    private final HousingDataService housingDataService;

    public HousingDecisionAgentLoop(
            ParseInputNode parse,
            CollectSurroundingNode surrounding,
            CollectTransitNode transit,
            ScoreCandidateNode score,
            GenerateReportNode report,
            WebSearchTool webSearchTool,
            HousingDecisionProperties properties,
            AgentGraphRunner runner,
            HousingDataService housingDataService) {
        graph = HousingDecisionGraphDefinition.create(
                parse, surrounding, transit, score, report, webSearchTool, properties);
        this.runner = Objects.requireNonNull(runner, "runner must not be null");
        this.housingDataService = Objects.requireNonNull(
                housingDataService, "housingDataService must not be null");
    }

    @Override
    public String id() {
        return HousingDecisionGraphDefinition.ID;
    }

    @Override
    public boolean supports(String text) {
        if (text == null) return false;
        String t = text;
        return containsAny(t, "租房", "租房子", "买房", "房价", "楼盘", "小区", "通勤",
                "中介", "房源", "首付", "房贷", "限购", "学区房", "合租", "整租", "两居", "一居")
                || containsAny(t, "预算", "离公司近", "离学校近")
                && containsAny(t, "住", "房", "公寓", "通勤", "两居", "一居");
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

        // 空白输入 → 引导用户补充
        if (input == null || input.isBlank()) {
            return AgentLoopResult.paused(
                    "请描述您的租房或购房需求，例如：\n" +
                    "- 公司在西湖区黄龙万科，预算 5000 以内，找附近两居室\n" +
                    "- 北京海淀 4000 左右一居室，通勤到中关村不超过 40 分钟",
                    context.attributes());
        }

        // 只有关键词没有具体信息 → 引导补充
        if (isVagueQuery(input)) {
            return AgentLoopResult.paused(
                    "您提到了租房/买房，请提供更具体的信息，例如：\n" +
                    "- 意向城市或区域\n" +
                    "- 预算范围\n" +
                    "- 目标地址（公司/学校）\n" +
                    "- 意向房源（至少 2 个备选方便对比）",
                    context.attributes());
        }

        // === 执行阶段 ===

        try {
            housingDataService.beginTrace();
            HousingDecisionState initial = HousingDecisionState.create(
                    input, context.attributes());
            String correlationKey = context.attribute(
                    "conversationKey", String.class).orElse("housing-decision");
            var result = runner.run(
                    graph,
                    java.util.UUID.randomUUID().toString(),
                    AgentEvent.userMessage(
                            correlationKey, input, context.attributes()),
                    initial);

            if (result.directive() == AgentDirective.COMPLETE) {
                HousingDecisionState state = result.state();
                HousingDataService.TraceSnapshot dataTrace = housingDataService.takeTrace();
                int searchCalls = state.getCity() == null ? 0 : 1;
                Set<String> tools = new LinkedHashSet<>(dataTrace.toolNames());
                if (searchCalls > 0) tools.add("searchWeb");
                return new AgentLoopResult(AgentLoopStatus.COMPLETED, result.output(),
                        WorkflowTraceMetadata.of(result.executedSteps(), 0,
                                searchCalls + dataTrace.toolCalls(), String.join(",", tools)));
            }
            housingDataService.takeTrace();
            if (result.directive() == AgentDirective.WAIT_INPUT) {
                return AgentLoopResult.paused(
                        result.output(), result.state().toSnapshot());
            }
            return AgentLoopResult.failed(result.output());

        } catch (Exception e) {
            housingDataService.takeTrace();
            log.error("住房决策执行异常: input={}", truncate(input, 60), e);
            return AgentLoopResult.failed("暂时无法处理您的租房/购房请求，请稍后重试。");
        }
    }

    /**
     * 判断是否为模糊查询（只有关键词没有具体内容）。
     */
    private static boolean isVagueQuery(String text) {
        String t = text.trim();
        // 纯关键词，不超过 6 个字，且没有具体的数字/地址信息
        if (t.length() > 6) return false;
        return !t.matches(".*[\\d元平号路区街城].*");
    }

    private static String truncate(String text, int maxLen) {
        if (text == null) return "";
        text = text.replace("\n", " ").trim();
        return text.length() > maxLen ? text.substring(0, maxLen) + "..." : text;
    }
}

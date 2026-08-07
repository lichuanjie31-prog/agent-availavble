package com.youkeda.assistant.feature.housing.graph;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentDirective;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentEvent;
import com.youkeda.assistant.feature.housing.HousingDecisionProperties;
import com.youkeda.assistant.feature.housing.HousingDecisionState;
import com.youkeda.assistant.feature.housing.node.CollectSurroundingNode;
import com.youkeda.assistant.feature.housing.node.CollectTransitNode;
import com.youkeda.assistant.feature.housing.node.GenerateReportNode;
import com.youkeda.assistant.feature.housing.node.ParseInputNode;
import com.youkeda.assistant.feature.housing.node.ScoreCandidateNode;
import com.youkeda.assistant.platform.agent.workflow.engine.AgentGraphRunner;
import com.youkeda.assistant.feature.chat.tool.search.WebSearchTool;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.contains;

class HousingDecisionGraphTest {

    @Test
    void followsWaitInputBackToParseThroughAnExplicitCycle() {
        CollectSurroundingNode surrounding = continuing(
                CollectSurroundingNode.class);
        CollectTransitNode transit = continuing(CollectTransitNode.class);
        ScoreCandidateNode score = continuing(ScoreCandidateNode.class);
        GenerateReportNode report = mock(GenerateReportNode.class);
        when(report.execute(any())).thenAnswer(invocation -> {
            HousingDecisionState state = invocation.getArgument(0);
            state.setOutput("住房决策报告");
            return state;
        });
        var graph = HousingDecisionGraphDefinition.create(
                new ParseInputNode(), surrounding, transit, score, report,
                mock(WebSearchTool.class),
                new HousingDecisionProperties());
        AgentGraphRunner runner = new AgentGraphRunner();

        var waiting = runner.run(
                graph,
                "task-1",
                AgentEvent.userMessage("account:user", "预算 5000", Map.of()),
                HousingDecisionState.create("预算 5000", Map.of()));
        var completed = runner.resume(
                graph,
                "task-1",
                AgentEvent.userMessage("account:user", "A 滨江 4500元 60平，B 萧山 3800元 55平，公司在黄龙", Map.of()),
                waiting.state(),
                waiting.currentNode(),
                waiting.executedSteps(),
                waiting.usedTokens());

        assertEquals(AgentDirective.WAIT_INPUT, waiting.directive());
        assertEquals(HousingGraphNodes.WAIT_INPUT, waiting.currentNode());
        assertEquals(AgentDirective.COMPLETE, completed.directive());
        assertEquals("住房决策报告", completed.output());
    }

    @Test
    void usesPurchaseSearchTermsForBuyRequest() {
        WebSearchTool search = mock(WebSearchTool.class);
        when(search.searchWeb(any(), any(), any())).thenReturn(
                "杭州未来小区 房源 200万 89平方米\n杭州滨江小区 二手房 230万 95平方米");
        GenerateReportNode report = mock(GenerateReportNode.class);
        when(report.execute(any())).thenAnswer(invocation -> {
            HousingDecisionState state = invocation.getArgument(0);
            state.setOutput("购房报告");
            return state;
        });
        var graph = HousingDecisionGraphDefinition.create(new ParseInputNode(),
                continuing(CollectSurroundingNode.class),
                continuing(CollectTransitNode.class),
                continuing(ScoreCandidateNode.class), report, search,
                new HousingDecisionProperties());

        new AgentGraphRunner().run(graph, "task-buy",
                AgentEvent.userMessage("user", "我想在杭州买房", Map.of()),
                HousingDecisionState.create("我想在杭州买房", Map.of()));

        verify(search).searchWeb(contains("买房"), any(), any());
    }

    private static <T> T continuing(Class<T> type) {
        T node = mock(type);
        if (node instanceof CollectSurroundingNode value) {
            when(value.execute(any())).thenAnswer(invocation -> invocation.getArgument(0));
        } else if (node instanceof CollectTransitNode value) {
            when(value.execute(any())).thenAnswer(invocation -> invocation.getArgument(0));
        } else if (node instanceof ScoreCandidateNode value) {
            when(value.execute(any())).thenAnswer(invocation -> invocation.getArgument(0));
        }
        return node;
    }
}

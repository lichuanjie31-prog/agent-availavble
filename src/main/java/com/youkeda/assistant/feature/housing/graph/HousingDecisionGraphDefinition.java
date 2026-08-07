package com.youkeda.assistant.feature.housing.graph;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentExecutionPolicy;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentGraph;
import com.youkeda.assistant.feature.housing.HousingDecisionProperties;
import com.youkeda.assistant.feature.housing.HousingDecisionState;
import com.youkeda.assistant.feature.housing.node.CollectSurroundingNode;
import com.youkeda.assistant.feature.housing.node.CollectTransitNode;
import com.youkeda.assistant.feature.housing.node.GenerateReportNode;
import com.youkeda.assistant.feature.housing.node.ParseInputNode;
import com.youkeda.assistant.feature.housing.node.ScoreCandidateNode;
import com.youkeda.assistant.feature.chat.tool.search.WebSearchTool;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 住房决策状态图，包含等待输入后返回解析节点的显式循环边。
 */
@Configuration
@EnableConfigurationProperties(HousingDecisionProperties.class)
public class HousingDecisionGraphDefinition {

    public static final String ID = "housing_decision";

    @Bean
    public AgentGraph<HousingDecisionState> housingDecisionGraph(
            ParseInputNode parse,
            CollectSurroundingNode surrounding,
            CollectTransitNode transit,
            ScoreCandidateNode score,
            GenerateReportNode report,
            WebSearchTool webSearchTool,
            HousingDecisionProperties properties) {
        return create(parse, surrounding, transit, score, report, webSearchTool, properties);
    }

    public static AgentGraph<HousingDecisionState> create(
            ParseInputNode parse,
            CollectSurroundingNode surrounding,
            CollectTransitNode transit,
            ScoreCandidateNode score,
            GenerateReportNode report,
            WebSearchTool webSearchTool,
            HousingDecisionProperties properties) {
        var parseNode = HousingGraphNodes.parse(parse);
        var waitNode = HousingGraphNodes.waitInput();
        var searchNode = HousingGraphNodes.searchHousing(webSearchTool);
        var surroundingNode = HousingGraphNodes.surrounding(surrounding);
        var transitNode = HousingGraphNodes.transit(transit);
        var scoreNode = HousingGraphNodes.score(score);
        var reportNode = HousingGraphNodes.report(report);
        return AgentGraph.<HousingDecisionState>builder(ID)
                .startAt(parseNode.id())
                .node(parseNode)
                .node(waitNode)
                .node(searchNode)
                .node(surroundingNode)
                .node(transitNode)
                .node(scoreNode)
                .node(reportNode)
                .edgeOn(parseNode.id(), waitNode.id(), 100,
                        HousingGraphNodes.NEED_INPUT)
                .edgeOn(parseNode.id(), searchNode.id(), 95,
                        HousingGraphNodes.SEARCH_NEEDED)
                .edgeOn(parseNode.id(), surroundingNode.id(), 90,
                        HousingGraphNodes.NEXT)
                .edgeOn(waitNode.id(), parseNode.id(), 100,
                        HousingGraphNodes.INPUT_RECEIVED)
                .edgeOn(searchNode.id(), surroundingNode.id(), 100,
                        HousingGraphNodes.NEXT)
                .edgeOn(surroundingNode.id(), transitNode.id(), 100,
                        HousingGraphNodes.NEXT)
                .edgeOn(transitNode.id(), scoreNode.id(), 100,
                        HousingGraphNodes.NEXT)
                .edgeOn(scoreNode.id(), reportNode.id(), 100,
                        HousingGraphNodes.NEXT)
                .policy(new AgentExecutionPolicy(
                        properties.getMaxSteps(),
                        8_000,
                        properties.getTimeout(),
                        Math.max(2, properties.getMaxRetries() + 2)))
                .build();
    }
}

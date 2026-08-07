package com.youkeda.assistant.feature.travel.guide.graph;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentExecutionPolicy;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentGraph;
import com.youkeda.assistant.platform.agent.workflow.react.ReActGraphFragment;
import com.youkeda.assistant.feature.chat.tool.search.WebSearchTool;
import com.youkeda.assistant.feature.travel.didi.TransitRouteTool;
import com.youkeda.assistant.feature.chat.tool.weather.WeatherTool;
import com.youkeda.assistant.feature.travel.guide.TravelGuideProperties;
import com.youkeda.assistant.feature.travel.guide.domain.TravelGuideState;
import dev.langchain4j.model.chat.ChatLanguageModel;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * 旅行攻略状态图定义。
 *
 * <p>TRIP_PLANNING 路径使用 ReAct 子图进行多轮数据收集。
 * 其他意图（门票、交通、通用）走简单线性路径。</p>
 */
@Configuration
@EnableConfigurationProperties(TravelGuideProperties.class)
public class TravelGuideGraphDefinition {

    public static final String ID = "travel_guide";

    @Bean
    public AgentGraph<TravelGuideState> travelGuideGraph(
            WebSearchTool webSearchTool,
            WeatherTool weatherTool,
            TransitRouteTool transitRouteTool,
            TravelGuideProperties properties,
            ChatLanguageModel chatModel) {
        return create(webSearchTool, weatherTool, transitRouteTool,
                properties, chatModel);
    }

    public static AgentGraph<TravelGuideState> create(
            WebSearchTool webSearchTool,
            WeatherTool weatherTool,
            TransitRouteTool transitRouteTool,
            TravelGuideProperties properties,
            ChatLanguageModel chatModel) {
        var parse = TravelGuideGraphNodes.parseInput();
        var observe = TravelGuideGraphNodes.observe();
        var reason = TravelGuideGraphNodes.reason(properties);
        var actSearch = TravelGuideGraphNodes.actSearch(webSearchTool, weatherTool);
        var generateTrip = TravelGuideGraphNodes.generateTrip(chatModel);
        var searchTicket = TravelGuideGraphNodes.searchTicket(webSearchTool);
        var generateTicket = TravelGuideGraphNodes.generateTicket(chatModel);
        var searchTransit = TravelGuideGraphNodes.searchTransit(webSearchTool, transitRouteTool);
        var searchGeneral = TravelGuideGraphNodes.searchGeneral(webSearchTool);
        var generateGeneral = TravelGuideGraphNodes.generateGeneral(chatModel);

        AgentGraph.Builder<TravelGuideState> graph = AgentGraph
                .<TravelGuideState>builder(ID)
                .startAt(parse.id())
                .policy(new AgentExecutionPolicy(
                        properties.maxSteps(),
                        12_000,
                        properties.timeout(),
                        Math.max(2, properties.maxRetries() + 2)));

        // Parse node — routes by intent
        graph.node(parse)
                .node(generateTrip)
                .node(searchTicket)
                .node(generateTicket)
                .node(searchTransit)
                .node(searchGeneral)
                .node(generateGeneral);

        // Intent routing edges from parse
        graph.edgeOn(parse.id(), observe.id(), 100, TravelGuideGraphNodes.INTENT_TRIP)
                .edgeOn(parse.id(), searchTicket.id(), 100, TravelGuideGraphNodes.INTENT_TICKET)
                .edgeOn(parse.id(), searchTransit.id(), 100, TravelGuideGraphNodes.INTENT_TRANSIT)
                .edgeOn(parse.id(), searchGeneral.id(), 100, TravelGuideGraphNodes.INTENT_GENERAL);

        // ReAct subgraph for TRIP_PLANNING
        ReActGraphFragment.addTo(graph, observe, reason, actSearch);

        // Reason node routing
        graph.edgeOn(reason.id(), generateTrip.id(), 80, TravelGuideGraphNodes.GENERATED);

        // Simple paths
        graph.edgeOn(searchTicket.id(), generateTicket.id(), 100, TravelGuideGraphNodes.DATA_COLLECTED)
                .edgeOn(searchGeneral.id(), generateGeneral.id(), 100, TravelGuideGraphNodes.DATA_COLLECTED);

        return graph.build();
    }
}

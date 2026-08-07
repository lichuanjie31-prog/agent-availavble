package com.youkeda.assistant.feature.travel.guide.graph;

import com.youkeda.assistant.feature.chat.tool.search.WebSearchTool;
import com.youkeda.assistant.feature.chat.tool.weather.WeatherTool;
import com.youkeda.assistant.feature.travel.didi.TransitRouteTool;
import com.youkeda.assistant.feature.travel.guide.TravelGuideProperties;
import com.youkeda.assistant.feature.travel.guide.domain.TravelGuideState;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentDirective;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentEvent;
import com.youkeda.assistant.platform.agent.workflow.engine.AgentGraphRunner;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TravelGuideStepBudgetTest {
    @Test
    void tripPlanningConvergesWithinDefaultStepBudget() {
        WebSearchTool search = mock(WebSearchTool.class);
        WeatherTool weather = mock(WeatherTool.class);
        when(search.searchWeb(any(), any(), any())).thenReturn("可用资料");
        when(weather.getWeather(any(), any())).thenReturn("晴天");
        var graph = TravelGuideGraphDefinition.create(search, weather,
                mock(TransitRouteTool.class),
                new TravelGuideProperties(true, 15, 3, Duration.ofSeconds(120)), null);

        var result = new AgentGraphRunner().run(graph, "travel-task",
                AgentEvent.userMessage("user", "十一去杭州玩三天", Map.of()),
                TravelGuideState.from("十一去杭州玩三天", "", null));

        assertEquals(AgentDirective.COMPLETE, result.directive());
    }

    @Test
    void transitRouteRemovesTransportWordsFromDestination() {
        WebSearchTool search = mock(WebSearchTool.class);
        TransitRouteTool transit = mock(TransitRouteTool.class);
        when(transit.planTransitRoute(any(), any(), any())).thenReturn("route");
        var graph = TravelGuideGraphDefinition.create(search, mock(WeatherTool.class), transit,
                new TravelGuideProperties(true, 15, 3, Duration.ofSeconds(120)), null);

        var result = new AgentGraphRunner().run(graph, "transit-task",
                AgentEvent.userMessage("user", "规划从北京天安门到故宫的公共交通路线。", Map.of()),
                TravelGuideState.from("规划从北京天安门到故宫的公共交通路线。", "", null));

        assertEquals(AgentDirective.COMPLETE, result.directive());
        org.mockito.Mockito.verify(transit).planTransitRoute(eq("北京天安门"), eq("故宫"), eq(null));
    }

    @Test
    void transitRouteKeepsMetroStationSuffixInDestination() {
        TransitRouteTool transit = mock(TransitRouteTool.class);
        when(transit.planTransitRoute(any(), any(), any())).thenReturn("route");
        var graph = TravelGuideGraphDefinition.create(mock(WebSearchTool.class),
                mock(WeatherTool.class), transit,
                new TravelGuideProperties(true, 15, 3, Duration.ofSeconds(120)), null);

        new AgentGraphRunner().run(graph, "transit-station-task",
                AgentEvent.userMessage("user", "从北京西站到西二旗地铁站怎么走", Map.of()),
                TravelGuideState.from("从北京西站到西二旗地铁站怎么走", "", null));

        org.mockito.Mockito.verify(transit).planTransitRoute(
                eq("北京西站"), eq("西二旗地铁站"), eq(null));
    }
}

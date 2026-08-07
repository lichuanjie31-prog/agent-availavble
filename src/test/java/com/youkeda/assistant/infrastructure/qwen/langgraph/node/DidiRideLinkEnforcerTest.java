package com.youkeda.assistant.infrastructure.qwen.langgraph.node;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.infrastructure.qwen.langgraph.AgentState;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DidiRideLinkEnforcerTest {

    @Test
    void forcesLinkToolCallAfterEstimate() throws Exception {
        AgentState state = new AgentState(Map.of(
                AgentState.TURN_ID, "turn-1",
                AgentState.ITERATION_COUNT, 2,
                AgentState.EXECUTED_TOOL_SIGNATURES, Set.of(
                        "estimateDidiRide:{\"fromLng\":\"120.02\","
                                + "\"fromLat\":\"30.31\",\"fromName\":\"起点\","
                                + "\"toLng\":\"120.10\",\"toLat\":\"30.22\","
                                + "\"toName\":\"终点\"}")));

        AiMessage result = DidiRideLinkEnforcer.forceLinkCall(
                "ride-hailing", state, AiMessage.from("报价完成"));

        assertTrue(result.hasToolExecutionRequests());
        assertEquals("generateDidiRideAppLink",
                result.toolExecutionRequests().get(0).name());
        JsonNode arguments = new ObjectMapper().readTree(
                result.toolExecutionRequests().get(0).arguments());
        assertEquals("120.02", arguments.path("fromLng").asText());
        assertEquals("", arguments.path("productCategory").asText());
    }

    @Test
    void replacesInventedUrlWithMcpReturnedLink() {
        String verified = "https://v.didi.cn/real?from=120.02&to=120.10";
        List<ChatMessage> history = List.of(ToolExecutionResultMessage.from(
                "call-1", "generateDidiRideAppLink",
                "{\"url\":\"" + verified + "\"}"));

        String result = DidiRideLinkEnforcer.ensureVerifiedLink(
                "ride-hailing", "点击 https://v.didi.cn/invented", history);

        assertTrue(result.contains(verified));
        assertFalse(result.contains("invented"));
    }
}

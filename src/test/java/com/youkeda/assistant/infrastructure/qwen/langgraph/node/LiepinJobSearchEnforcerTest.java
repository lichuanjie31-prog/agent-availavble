package com.youkeda.assistant.infrastructure.qwen.langgraph.node;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.infrastructure.qwen.langgraph.AgentState;
import dev.langchain4j.data.message.AiMessage;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiepinJobSearchEnforcerTest {

    @Test
    void forcesRealSearchWhenModelReturnsText() throws Exception {
        AgentState state = new AgentState(Map.of(
                AgentState.TURN_ID, "turn-1",
                AgentState.CURRENT_QUERY, "Java Agent 开发，上海，推荐五个岗位"));

        AiMessage result = LiepinJobSearchEnforcer.forceSearchCall(
                "career-job-matching", state, AiMessage.from("泛化建议"));

        assertTrue(result.hasToolExecutionRequests());
        assertEquals("searchLiepinJobs", result.toolExecutionRequests().get(0).name());
        JsonNode arguments = new ObjectMapper().readTree(
                result.toolExecutionRequests().get(0).arguments());
        assertEquals("Java AI Agent", arguments.path("keyword").asText());
        assertEquals("上海", arguments.path("city").asText());
        assertEquals(5, arguments.path("limit").asInt());
    }

    @Test
    void doesNotRepeatCompletedSearch() {
        AgentState state = new AgentState(Map.of(
                AgentState.CURRENT_QUERY, "Java 后端岗位",
                AgentState.EXECUTED_TOOL_SIGNATURES,
                Set.of("searchLiepinJobs:{\"keyword\":\"Java 后端\"}")));

        AiMessage result = LiepinJobSearchEnforcer.forceSearchCall(
                "career-job-matching", state, AiMessage.from("岗位结果"));

        assertFalse(result.hasToolExecutionRequests());
        assertEquals("岗位结果", result.text());
    }
}

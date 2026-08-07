package com.youkeda.assistant.infrastructure.qwen.langgraph;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LangGraphAgentWorkflowTest {
    @Test
    void explainsExhaustedModelQuota() {
        assertEquals(LangGraphAgentWorkflow.QUOTA_FALLBACK,
                LangGraphAgentWorkflow.userFacingError(
                        "OpenAiHttpException: code=insufficient_quota, free quota has been exhausted"));
    }

    @Test
    void keepsGenericFallbackForUnknownErrors() {
        assertEquals(LangGraphAgentWorkflow.FALLBACK,
                LangGraphAgentWorkflow.userFacingError("connection reset"));
    }

    @Test
    void explainsWorkspaceEndpointPermissionMismatch() {
        assertEquals(LangGraphAgentWorkflow.ACCESS_FALLBACK,
                LangGraphAgentWorkflow.userFacingError(
                        "OpenAiHttpException: code=access_denied, Workspace endpoint access denied"));
    }

    @Test
    void executesToolRequestedOnLastAllowedToolRound() {
        AgentState state = stateWithPendingTool(3);
        assertEquals(LangGraphAgentWorkflow.ROUTE_TOOLS,
                LangGraphAgentWorkflow.routeAfterModel(state));
    }

    @Test
    void stopsAdditionalToolRequestAfterToolRoundLimit() {
        AgentState state = stateWithPendingTool(4);
        assertEquals(LangGraphAgentWorkflow.ROUTE_END,
                LangGraphAgentWorkflow.routeAfterModel(state));
    }

    @Test
    void givesRideHailingEnoughRoundsToGenerateLink() {
        AgentState state = new AgentState(Map.of(
                AgentState.PENDING_TOOL_CALLS,
                List.of(new PendingToolCall("call", "generateDidiRideAppLink", "{}")),
                AgentState.ACTIVE_SKILL_NAMES, List.of("ride-hailing"),
                AgentState.ITERATION_COUNT, 5));

        assertEquals(LangGraphAgentWorkflow.ROUTE_TOOLS,
                LangGraphAgentWorkflow.routeAfterModel(state));
    }

    @Test
    void toolStepReturnsToModelUnlessRuntimeErrorExists() {
        assertEquals("model", LangGraphAgentWorkflow.routeAfterTools(new AgentState(Map.of())));
        assertEquals(LangGraphAgentWorkflow.ROUTE_END,
                LangGraphAgentWorkflow.routeAfterTools(
                        new AgentState(Map.of(AgentState.ERROR, "blocked"))));
    }

    private static AgentState stateWithPendingTool(int iterationCount) {
        return new AgentState(Map.of(
                AgentState.PENDING_TOOL_CALLS,
                List.of(new PendingToolCall("call", "browserOpen", "{}")),
                AgentState.ITERATION_COUNT, iterationCount));
    }
}

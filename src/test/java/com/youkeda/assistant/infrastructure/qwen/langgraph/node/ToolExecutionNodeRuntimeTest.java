package com.youkeda.assistant.infrastructure.qwen.langgraph.node;

import com.youkeda.assistant.infrastructure.qwen.langgraph.AgentState;
import com.youkeda.assistant.infrastructure.qwen.langgraph.PendingToolCall;
import com.youkeda.assistant.infrastructure.persistence.memory.AgentMemoryManager;
import com.youkeda.assistant.platform.tool.runtime.AgentToolRegistry;
import com.youkeda.assistant.platform.tool.runtime.AgentToolResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.ArgumentCaptor;

class ToolExecutionNodeRuntimeTest {
    @Test
    void identicalToolAndArgumentsExecuteOnlyOnce() {
        AgentToolRegistry registry = mock(AgentToolRegistry.class);
        when(registry.execute(any(), any())).thenAnswer(invocation ->
                AgentToolResult.success(invocation.getArgument(0), "ok"));
        ToolExecutionNode node = new ToolExecutionNode(mock(AgentMemoryManager.class), registry);
        PendingToolCall first = new PendingToolCall("call-1", "searchWeb", "{\"q\":\"x\"}");
        PendingToolCall duplicate = new PendingToolCall("call-2", "searchWeb", "{\"q\":\"x\"}");

        Map<String, Object> update = node.apply(state(List.of(first, duplicate)));

        verify(registry, times(1)).execute(any(), any());
        assertEquals(1, update.get(AgentState.TOOL_FAILURE_COUNT));
        assertEquals(1, ((Set<?>) update.get(AgentState.EXECUTED_TOOL_SIGNATURES)).size());
    }

    @Test
    void threeConsecutiveToolFailuresStopLoop() {
        AgentToolRegistry registry = mock(AgentToolRegistry.class);
        when(registry.execute(any(), any())).thenAnswer(invocation ->
                AgentToolResult.failure(invocation.getArgument(0), "failed", false));
        ToolExecutionNode node = new ToolExecutionNode(mock(AgentMemoryManager.class), registry);

        Map<String, Object> update = node.apply(state(List.of(
                new PendingToolCall("1", "a", "{}"),
                new PendingToolCall("2", "b", "{}"),
                new PendingToolCall("3", "c", "{}"))));

        assertEquals(3, update.get(AgentState.TOOL_FAILURE_COUNT));
        assertTrue(update.containsKey(AgentState.ERROR));
    }

    @Test
    void propagatesAgentAndKnowledgeAccountToToolRuntime() {
        AgentToolRegistry registry = mock(AgentToolRegistry.class);
        when(registry.execute(any(), any())).thenAnswer(invocation ->
                AgentToolResult.success(invocation.getArgument(0), "ok"));
        ToolExecutionNode node = new ToolExecutionNode(mock(AgentMemoryManager.class), registry);
        AgentState state = new AgentState(Map.of(
                AgentState.USER_ID, "user:conversation",
                AgentState.TURN_ID, "turn",
                AgentState.AGENT_ID, "learning-agent",
                AgentState.KNOWLEDGE_ACCOUNT_ID, "account-1",
                AgentState.ACTIVE_SKILL_NAMES, List.of("study-coach"),
                AgentState.ALLOWED_TOOL_NAMES, Set.of("searchKnowledge"),
                AgentState.PENDING_TOOL_CALLS,
                List.of(new PendingToolCall("call", "searchKnowledge", "{}"))));

        node.apply(state);

        ArgumentCaptor<AgentToolRegistry.ExecutionContext> context =
                ArgumentCaptor.forClass(AgentToolRegistry.ExecutionContext.class);
        verify(registry).execute(any(), context.capture());
        assertEquals("learning-agent", context.getValue().agentId());
        assertEquals("account-1", context.getValue().knowledgeAccountId());
    }

    private static AgentState state(List<PendingToolCall> calls) {
        return new AgentState(Map.of(
                AgentState.USER_ID, "user:conversation",
                AgentState.TURN_ID, "turn",
                AgentState.ALLOWED_TOOL_NAMES, Set.of("searchWeb", "a", "b", "c"),
                AgentState.PENDING_TOOL_CALLS, calls,
                AgentState.TOOL_FAILURE_COUNT, 0,
                AgentState.EXECUTED_TOOL_SIGNATURES, Set.of()));
    }
}

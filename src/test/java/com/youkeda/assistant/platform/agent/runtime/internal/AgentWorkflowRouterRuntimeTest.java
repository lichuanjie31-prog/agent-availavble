package com.youkeda.assistant.platform.agent.runtime.internal;

import com.youkeda.assistant.platform.agent.workflow.langgraph.AgentWorkflowRouter;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import com.youkeda.assistant.platform.agent.model.RunContext;
import com.youkeda.assistant.platform.agent.runtime.AgentDefinition;
import com.youkeda.assistant.platform.agent.runtime.AgentRuntime;
import com.youkeda.assistant.platform.agent.routing.IntentDecision;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;

class AgentWorkflowRouterRuntimeTest {
    @Test
    void gatewayAlwaysDelegatesThroughRuntime() {
        AgentDefinitionRouter router = mock(AgentDefinitionRouter.class);
        AgentRuntime runtime = mock(AgentRuntime.class);
        RunContext context = new RunContext("run-1", "conversation-1",
                Instant.now(), Map.of());
        AgentRequest request = new AgentRequest("request-1", "conversation-1", "user-1",
                new AgentRequest.TextContent("hello"), Map.of(), context);
        AgentDefinition definition = new AgentDefinition("chat-agent",
                AgentDefinition.ExecutionKind.AGENT, "", 6, Duration.ofSeconds(60),
                Set.of(), Set.of("calculateExpression"),
                AgentDefinition.CheckpointPolicy.ON_PENDING);
        AgentResult expected = new AgentResult.TextResult("ok");
        IntentDecision decision = new IntentDecision(
                "general-chat", "chat-agent", 0.5, "default-route");
        when(router.routeDecision(request)).thenReturn(decision);
        when(router.definition(decision)).thenReturn(definition);
        when(runtime.run(eq(definition), any(AgentRequest.class), eq(context))).thenReturn(expected);

        AgentResult actual = new AgentWorkflowRouter(router, runtime,
                ignored -> java.util.Optional.empty()).execute(request);

        assertSame(expected, actual);
        verify(runtime).run(eq(definition),
                org.mockito.ArgumentMatchers.argThat(routed ->
                        "general-chat".equals(routed.attributes().get("intent"))),
                eq(context));
    }
}

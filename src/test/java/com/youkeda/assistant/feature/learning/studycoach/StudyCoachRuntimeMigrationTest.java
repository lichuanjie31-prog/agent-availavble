package com.youkeda.assistant.feature.learning.studycoach;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopResult;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopStatus;
import com.youkeda.assistant.platform.agent.runtime.internal.AgentRuntimeHandler;
import com.youkeda.assistant.platform.agent.runtime.internal.RuntimeExecution;
import com.youkeda.assistant.feature.learning.application.StudyCoachService;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import com.youkeda.assistant.platform.agent.model.RunContext;
import com.youkeda.assistant.platform.agent.runtime.AgentDefinition;
import com.youkeda.assistant.platform.tool.ToolExecutor;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StudyCoachRuntimeMigrationTest {
    @Test
    void studyCoachHandlerExecutesDomainWorkflowDirectly() {
        StudyCoachService service = mock(StudyCoachService.class);
        when(service.handle(any())).thenReturn(new AgentLoopResult(
                AgentLoopStatus.COMPLETED, "plan ready", Map.of("planId", "p-1")));
        ToolExecutor toolExecutor = mock(ToolExecutor.class);
        StudyCoachHandler handler = new StudyCoachHandler(service, toolExecutor);

        RunContext context = new RunContext("run-1", "conversation-1",
                Instant.now(), Map.of());
        AgentRequest request = new AgentRequest("request-1", "conversation-1", "user-1",
                new AgentRequest.TextContent("study mathematics for two hours"), Map.of(), context);
        AgentDefinition definition = new AgentDefinition(StudyCoachAgentLoop.ID,
                AgentDefinition.ExecutionKind.AGENT, "", 6, Duration.ofSeconds(60),
                Set.of("study-coach"), Set.of("searchKnowledge"),
                AgentDefinition.CheckpointPolicy.ON_PENDING);

        RuntimeExecution execution = handler.run(definition, request, context);

        assertEquals("study_coach", execution.state().agentId());
        assertEquals(Set.of("searchKnowledge"), execution.state().allowedTools());
        assertEquals("study-coach", execution.state().selectedSkillId());
        assertEquals("plan ready",
                assertInstanceOf(AgentResult.TextResult.class, execution.result()).text());
    }
}

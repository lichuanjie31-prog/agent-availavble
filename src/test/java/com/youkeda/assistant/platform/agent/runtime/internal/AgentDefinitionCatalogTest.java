package com.youkeda.assistant.platform.agent.runtime.internal;

import com.youkeda.assistant.platform.tool.runtime.AgentToolAllowlistCatalog;
import com.youkeda.assistant.platform.agent.runtime.AgentDefinition;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgentDefinitionCatalogTest {
    private final AgentDefinitionCatalog catalog =
            new AgentDefinitionCatalog(new AgentToolAllowlistCatalog());

    @Test
    void classifiesAgentsWorkflowsAndScheduledJobs() {
        assertEquals(AgentDefinition.ExecutionKind.AGENT,
                catalog.definition("chat-agent").kind());
        assertEquals(AgentDefinition.ExecutionKind.AGENT,
                catalog.definition("study_coach").kind());
        assertEquals(AgentDefinition.ExecutionKind.WORKFLOW,
                catalog.definition("smart_briefing").kind());
        assertEquals(AgentDefinition.ExecutionKind.WORKFLOW,
                catalog.definition("housing_decision").kind());
        assertEquals(AgentDefinition.ExecutionKind.WORKFLOW,
                catalog.definition("travel_guide").kind());
        assertEquals(AgentDefinition.ExecutionKind.WORKFLOW,
                catalog.definition("course_material_indexing").kind());
        assertEquals(AgentDefinition.ExecutionKind.SCHEDULED_JOB,
                catalog.definition("daily_study_task").kind());
        assertEquals(AgentDefinition.ExecutionKind.SCHEDULED_JOB,
                catalog.definition("weekly_learning_review").kind());
        assertEquals(AgentDefinition.ExecutionKind.SCHEDULED_JOB,
                catalog.definition("exam_sprint_review").kind());
    }

    @Test
    void unknownDefinitionUsesMinimalSafeTools() {
        AgentDefinition unknown = catalog.definition("unknown-business-agent");
        assertEquals(AgentDefinition.ExecutionKind.WORKFLOW, unknown.kind());
        assertEquals(2, unknown.defaultTools().size());
        assertTrue(unknown.defaultTools().contains("calculateExpression"));
        assertTrue(unknown.defaultTools().contains("getCurrentDateTime"));
    }
}

package com.youkeda.assistant.platform.tool.runtime;

import com.youkeda.assistant.platform.agent.model.RunContext;
import com.youkeda.assistant.platform.tool.ToolDecision;
import com.youkeda.assistant.platform.tool.ToolDescriptor;
import com.youkeda.assistant.platform.tool.ToolSelectionContext;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DefaultToolPolicyTest {
    @Test
    void rejectsToolOutsideCurrentSelectionWhenNoSkillIsActive() {
        DefaultToolPolicy policy = new DefaultToolPolicy(new AgentToolAllowlistCatalog());
        ToolDescriptor browserOpen = new ToolDescriptor(
                "browserOpen", "open", "chat", "browser", false, true);
        ToolSelectionContext context = new ToolSelectionContext(
                AgentToolAllowlistCatalog.CHAT_AGENT, "", "",
                new RunContext("run", "user", Instant.now(), Map.of()),
                Set.of("calculateExpression"), Set.of());

        assertEquals(ToolDecision.Status.REJECTED,
                policy.evaluate(browserOpen, context).status());
    }
}

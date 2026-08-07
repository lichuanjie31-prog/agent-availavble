package com.youkeda.assistant.platform.tool.runtime;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolAvailabilityPolicyTest {

    @Test
    void usesSafeDefaultsWhenConfigurationIsEmpty() {
        AgentToolProperties properties = new AgentToolProperties();
        properties.setDefaultAllowlist(Arrays.asList("", "  ", null));

        ToolAvailabilityPolicy policy = new ToolAvailabilityPolicy(properties);

        assertTrue(policy.isEnabled("calculateExpression"));
        assertTrue(policy.isEnabled("planTransitRoute"));
        assertFalse(policy.isEnabled("browserOpen"));
        assertFalse(policy.isEnabled("launch"));
    }
}

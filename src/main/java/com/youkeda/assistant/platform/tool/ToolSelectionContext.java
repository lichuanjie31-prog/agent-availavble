package com.youkeda.assistant.platform.tool;

import com.youkeda.assistant.platform.agent.model.RunContext;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/** 本轮 Tool 选择和执行授权所需的中立上下文。 */
public record ToolSelectionContext(
        String agentId,
        String intent,
        String skillId,
        RunContext runContext,
        Set<String> requestedToolNames,
        Set<String> approvedToolNames) {

    public ToolSelectionContext {
        agentId = requireText(agentId, "agentId");
        intent = Objects.requireNonNullElse(intent, "");
        skillId = Objects.requireNonNullElse(skillId, "");
        runContext = Objects.requireNonNull(runContext, "runContext must not be null");
        requestedToolNames = immutable(requestedToolNames);
        approvedToolNames = immutable(approvedToolNames);
    }

    public boolean isApproved(String toolName) {
        return approvedToolNames.contains(toolName);
    }

    private static Set<String> immutable(Set<String> values) {
        return values == null ? Set.of() : Set.copyOf(new LinkedHashSet<>(values));
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value;
    }
}

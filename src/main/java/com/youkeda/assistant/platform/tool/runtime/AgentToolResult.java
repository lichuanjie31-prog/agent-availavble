package com.youkeda.assistant.platform.tool.runtime;

import java.util.Objects;

/**
 * 工具执行结果，可作为下一轮 Observation。
 */
public record AgentToolResult(
        String callId,
        String toolName,
        boolean successful,
        boolean retryable,
        String output) {

    public AgentToolResult {
        callId = Objects.requireNonNull(callId, "callId must not be null");
        toolName = Objects.requireNonNull(toolName, "toolName must not be null");
        output = Objects.requireNonNullElse(output, "");
    }

    public static AgentToolResult success(AgentToolCall call, String output) {
        return new AgentToolResult(
                call.id(), call.name(), true, false, output);
    }

    public static AgentToolResult failure(
            AgentToolCall call, String output, boolean retryable) {
        return new AgentToolResult(
                call.id(), call.name(), false, retryable, output);
    }
}

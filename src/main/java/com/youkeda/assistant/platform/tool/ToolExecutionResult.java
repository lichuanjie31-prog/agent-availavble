package com.youkeda.assistant.platform.tool;

import java.util.Objects;

/** ToolExecutor 统一返回的执行结果。 */
public record ToolExecutionResult(
        String callId,
        String toolName,
        Status status,
        String output,
        boolean retryable,
        long durationMillis) {

    public ToolExecutionResult {
        callId = Objects.requireNonNullElse(callId, "");
        toolName = Objects.requireNonNullElse(toolName, "");
        status = Objects.requireNonNull(status, "status must not be null");
        output = Objects.requireNonNullElse(output, "");
        if (durationMillis < 0) {
            throw new IllegalArgumentException("durationMillis must not be negative");
        }
    }

    public boolean successful() {
        return status == Status.SUCCESS;
    }

    public enum Status {
        SUCCESS,
        INVALID_ARGUMENT,
        NOT_FOUND,
        RATE_LIMITED,
        TIMEOUT,
        REJECTED,
        FAILED
    }
}

package com.youkeda.assistant.platform.tool;

import java.util.Objects;

/** ToolPolicy 的稳定决策结果。 */
public record ToolDecision(Status status, String reason) {

    public ToolDecision {
        status = Objects.requireNonNull(status, "status must not be null");
        reason = Objects.requireNonNullElse(reason, "");
    }

    public boolean allowed() {
        return status == Status.ALLOWED;
    }

    public static ToolDecision allow() {
        return new ToolDecision(Status.ALLOWED, "");
    }

    public static ToolDecision reject(String reason) {
        return new ToolDecision(Status.REJECTED, reason);
    }

    public static ToolDecision requireApproval(String reason) {
        return new ToolDecision(Status.APPROVAL_REQUIRED, reason);
    }

    public enum Status {
        ALLOWED,
        REJECTED,
        APPROVAL_REQUIRED
    }
}

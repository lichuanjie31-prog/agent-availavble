package com.youkeda.assistant.platform.tool;

import java.util.Objects;

/** 一次与具体 Tool 框架无关的调用请求。 */
public record ToolInvocation(String callId, String toolName, String arguments) {

    public ToolInvocation {
        callId = requireText(callId, "callId");
        toolName = requireText(toolName, "toolName");
        arguments = Objects.requireNonNullElse(arguments, "{}");
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value;
    }
}

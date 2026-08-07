package com.youkeda.assistant.platform.tool.runtime;

import java.util.Objects;

/**
 * 与模型供应商无关的工具调用请求。
 */
public record AgentToolCall(
        String id,
        String name,
        String arguments) {

    public AgentToolCall {
        id = requireText(id, "tool call id must not be blank");
        name = requireText(name, "tool name must not be blank");
        arguments = Objects.requireNonNullElse(arguments, "{}");
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }
}

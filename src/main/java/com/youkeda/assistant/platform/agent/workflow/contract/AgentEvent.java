package com.youkeda.assistant.platform.agent.workflow.contract;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 推动 Agent 图执行的外部事件。
 */
public record AgentEvent(
        String id,
        String type,
        String correlationKey,
        String input,
        Map<String, Object> attributes) {

    public AgentEvent {
        id = requireText(id, "event id must not be blank");
        type = requireText(type, "event type must not be blank");
        correlationKey = requireText(
                correlationKey, "correlation key must not be blank");
        input = Objects.requireNonNullElse(input, "");
        attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
    }

    public static AgentEvent userMessage(
            String correlationKey,
            String input,
            Map<String, Object> attributes) {
        return new AgentEvent(
                UUID.randomUUID().toString(),
                "user_message",
                correlationKey,
                input,
                attributes);
    }

    public <T> T attribute(String name, Class<T> type) {
        Object value = attributes.get(name);
        return type.isInstance(value) ? type.cast(value) : null;
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }
}

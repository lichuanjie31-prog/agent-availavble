package com.youkeda.assistant.platform.agent.workflow.contract;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Agent 执行的只读输入。
 */
public record AgentLoopContext(String input, Map<String, Object> attributes) {

    public AgentLoopContext {
        input = Objects.requireNonNull(input, "input must not be null");
        attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
    }

    public static AgentLoopContext of(String input) {
        return new AgentLoopContext(input, Map.of());
    }

    public <T> Optional<T> attribute(String name, Class<T> type) {
        Objects.requireNonNull(name, "name must not be null");
        Objects.requireNonNull(type, "type must not be null");
        return Optional.ofNullable(attributes.get(name))
                .filter(type::isInstance)
                .map(type::cast);
    }
}

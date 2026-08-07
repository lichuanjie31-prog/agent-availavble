package com.youkeda.assistant.platform.agent.model;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** 单次 Agent 执行的渠道无关上下文。 */
public record RunContext(
        String runId,
        String correlationId,
        Instant startedAt,
        Map<String, Object> attributes) {

    public RunContext {
        runId = requireText(runId, "runId");
        correlationId = requireText(correlationId, "correlationId");
        startedAt = Objects.requireNonNull(startedAt, "startedAt must not be null");
        attributes = attributes == null
                ? Map.of() : Map.copyOf(new LinkedHashMap<>(attributes));
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return value;
    }
}

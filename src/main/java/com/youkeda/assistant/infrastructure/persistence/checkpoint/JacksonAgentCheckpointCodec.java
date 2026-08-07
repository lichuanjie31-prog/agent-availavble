package com.youkeda.assistant.infrastructure.persistence.checkpoint;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.platform.agent.checkpoint.AgentCheckpointCodec;

import java.util.Objects;

/**
 * 基于 Jackson 的强类型检查点编解码器。
 */
public final class JacksonAgentCheckpointCodec<S>
        implements AgentCheckpointCodec<S> {

    private final ObjectMapper objectMapper;
    private final Class<S> stateType;

    public JacksonAgentCheckpointCodec(
            ObjectMapper objectMapper, Class<S> stateType) {
        this.objectMapper = Objects.requireNonNull(
                objectMapper, "objectMapper must not be null");
        this.stateType = Objects.requireNonNull(
                stateType, "stateType must not be null");
    }

    @Override
    public String encode(S state) {
        try {
            return objectMapper.writeValueAsString(state);
        } catch (JsonProcessingException error) {
            throw new IllegalArgumentException(
                    "cannot encode Agent checkpoint", error);
        }
    }

    @Override
    public S decode(String checkpoint) {
        if (checkpoint == null || checkpoint.isBlank()) {
            throw new IllegalArgumentException("Agent checkpoint must not be blank");
        }
        try {
            return objectMapper.readValue(checkpoint, stateType);
        } catch (JsonProcessingException error) {
            throw new IllegalArgumentException(
                    "cannot decode Agent checkpoint", error);
        }
    }
}

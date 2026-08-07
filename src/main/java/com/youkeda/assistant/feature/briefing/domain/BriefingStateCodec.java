package com.youkeda.assistant.feature.briefing.domain;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.platform.agent.checkpoint.AgentCheckpointCodec;

import java.util.Objects;

/**
 * BriefingState 的检查点序列化编解码器。
 */
public final class BriefingStateCodec implements AgentCheckpointCodec<BriefingState> {

    private final ObjectMapper objectMapper;

    public BriefingStateCodec(ObjectMapper objectMapper) {
        this.objectMapper = Objects.requireNonNull(
                objectMapper, "objectMapper must not be null");
    }

    @Override
    public String encode(BriefingState state) {
        try {
            return objectMapper.writeValueAsString(state);
        } catch (JsonProcessingException error) {
            throw new IllegalStateException("保存简报状态检查点失败", error);
        }
    }

    @Override
    public BriefingState decode(String checkpoint) {
        if (checkpoint == null || checkpoint.isBlank()) {
            throw new IllegalStateException("简报状态检查点为空");
        }
        try {
            return objectMapper.readValue(checkpoint, BriefingState.class);
        } catch (JsonProcessingException error) {
            throw new IllegalStateException("读取简报状态检查点失败", error);
        }
    }
}

package com.youkeda.assistant.platform.agent.workflow.contract;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 一次 Agent 执行的统一结果。
 *
 * @param replyRequired 是否需要路由层回复消息，false 表示 loop 已自行发送
 */
public record AgentLoopResult(
        AgentLoopStatus status,
        String output,
        Map<String, Object> state,
        boolean replyRequired) {

    public AgentLoopResult {
        status = Objects.requireNonNull(status, "status must not be null");
        output = output == null ? "" : output;
        state = state == null ? Map.of() : Map.copyOf(state);
    }

    public AgentLoopResult(AgentLoopStatus status, String output, Map<String, Object> state) {
        this(status, output, state, true);
    }

    public static AgentLoopResult completed(String output) {
        return new AgentLoopResult(AgentLoopStatus.COMPLETED, output, Map.of(), true);
    }

    /** Graph 内的 deliver 节点已通过 router 发送，路由层无需重复回复。 */
    public static AgentLoopResult completedNoReply(String output) {
        return new AgentLoopResult(AgentLoopStatus.COMPLETED, output, Map.of(), false);
    }

    public static AgentLoopResult paused(String output, Map<String, Object> state) {
        return new AgentLoopResult(AgentLoopStatus.PAUSED, output, sanitizeState(state));
    }

    private static Map<String, Object> sanitizeState(Map<String, Object> state) {
        if (state == null) return Map.of();
        Map<String, Object> clean = new LinkedHashMap<>();
        state.forEach((k, v) -> {
            if (k != null && v != null) clean.put(k, v);
        });
        return clean;
    }

    public static AgentLoopResult failed(String output) {
        return new AgentLoopResult(AgentLoopStatus.FAILED, output, Map.of());
    }
}

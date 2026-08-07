package com.youkeda.assistant.platform.agent.checkpoint;

import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.runtime.AgentDefinition;
import com.youkeda.assistant.platform.agent.runtime.AgentState;
import com.youkeda.assistant.platform.agent.runtime.PendingAction;

import java.time.Instant;

/** 可恢复 Runtime 的渠道无关检查点。 */
public record AgentCheckpoint(
        String checkpointId,
        AgentDefinition definition,
        AgentRequest request,
        AgentState state,
        PendingAction pendingAction,
        Instant createdAt,
        Instant expiresAt) {
}

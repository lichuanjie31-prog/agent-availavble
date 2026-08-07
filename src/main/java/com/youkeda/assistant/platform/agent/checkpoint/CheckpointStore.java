package com.youkeda.assistant.platform.agent.checkpoint;

import com.youkeda.assistant.platform.agent.model.AgentResult;

import java.util.Optional;

/** 短期和持久化检查点实现共同遵循的原子接口。 */
public interface CheckpointStore {
    void save(AgentCheckpoint checkpoint);

    Optional<AgentCheckpoint> find(String checkpointId);

    Optional<AgentCheckpoint> findPending(String userId, String conversationId);

    Claim claim(String checkpointId, String commandId);

    void complete(String checkpointId, String commandId, AgentResult result);

    enum ClaimStatus { CLAIMED, DUPLICATE, MISSING_OR_EXPIRED, BUSY }

    record Claim(ClaimStatus status, AgentCheckpoint checkpoint, AgentResult previousResult) {}
}

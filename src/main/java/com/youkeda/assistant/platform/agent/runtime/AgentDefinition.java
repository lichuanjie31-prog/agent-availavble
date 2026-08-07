package com.youkeda.assistant.platform.agent.runtime;

import java.time.Duration;
import java.util.Objects;
import java.util.Set;

/** 不含 Spring Bean 和会话状态的 Agent 静态定义。 */
public record AgentDefinition(
        String agentId,
        ExecutionKind kind,
        String instructions,
        int maxSteps,
        Duration timeout,
        Set<String> allowedSkills,
        Set<String> defaultTools,
        CheckpointPolicy checkpointPolicy) {

    public AgentDefinition {
        if (agentId == null || agentId.isBlank()) {
            throw new IllegalArgumentException("agentId must not be blank");
        }
        kind = Objects.requireNonNull(kind, "kind must not be null");
        instructions = Objects.requireNonNullElse(instructions, "");
        if (maxSteps < 1) throw new IllegalArgumentException("maxSteps must be positive");
        timeout = Objects.requireNonNull(timeout, "timeout must not be null");
        if (timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("timeout must be positive");
        }
        allowedSkills = allowedSkills == null ? Set.of() : Set.copyOf(allowedSkills);
        defaultTools = defaultTools == null ? Set.of() : Set.copyOf(defaultTools);
        checkpointPolicy = Objects.requireNonNull(
                checkpointPolicy, "checkpointPolicy must not be null");
    }

    public enum ExecutionKind { AGENT, WORKFLOW, SCHEDULED_JOB }

    public enum CheckpointPolicy { NONE, ON_PENDING, EACH_STEP }
}

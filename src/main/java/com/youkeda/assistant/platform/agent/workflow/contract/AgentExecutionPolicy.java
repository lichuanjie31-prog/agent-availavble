package com.youkeda.assistant.platform.agent.workflow.contract;

import java.time.Duration;
import java.util.Objects;

/**
 * 单次 Agent 图运行的资源边界。
 */
public record AgentExecutionPolicy(
        int maxSteps,
        long tokenBudget,
        Duration timeout,
        int maxNodeVisits) {

    public static final AgentExecutionPolicy DEFAULT =
            new AgentExecutionPolicy(24, 16_000, Duration.ofMinutes(2), 8);

    public AgentExecutionPolicy {
        if (maxSteps <= 0) {
            throw new IllegalArgumentException("maxSteps must be positive");
        }
        if (tokenBudget <= 0) {
            throw new IllegalArgumentException("tokenBudget must be positive");
        }
        timeout = Objects.requireNonNull(timeout, "timeout must not be null");
        if (timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("timeout must be positive");
        }
        if (maxNodeVisits <= 0) {
            throw new IllegalArgumentException("maxNodeVisits must be positive");
        }
    }
}

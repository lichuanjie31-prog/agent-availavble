package com.youkeda.assistant.platform.agent.runtime.task;

import java.time.Duration;
import java.util.Objects;

/**
 * Agent 任务的资源与时间边界。
 */
public record AgentTaskPolicy(int maxSteps, long tokenBudget, Duration timeout) {

    public static final AgentTaskPolicy DEFAULT = new AgentTaskPolicy(
            20, 20_000, Duration.ofMinutes(10));

    public AgentTaskPolicy {
        if (maxSteps <= 0) {
            throw new IllegalArgumentException("最大步数必须大于 0");
        }
        if (tokenBudget <= 0) {
            throw new IllegalArgumentException("Token 预算必须大于 0");
        }
        Objects.requireNonNull(timeout, "超时时间不能为空");
        if (timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("超时时间必须大于 0");
        }
    }
}

package com.youkeda.assistant.platform.agent.workflow.contract;

import java.util.Objects;

/**
 * Agent 图运行完成、挂起或终止时的快照。
 */
public record AgentRunResult<S>(
        AgentDirective directive,
        String currentNode,
        S state,
        String output,
        int executedSteps,
        long usedTokens) {

    public AgentRunResult {
        directive = Objects.requireNonNull(
                directive, "directive must not be null");
        currentNode = Objects.requireNonNull(
                currentNode, "currentNode must not be null");
        state = Objects.requireNonNull(state, "state must not be null");
        output = Objects.requireNonNullElse(output, "");
        if (executedSteps < 0 || usedTokens < 0) {
            throw new IllegalArgumentException(
                    "execution counters must not be negative");
        }
    }

    public boolean isTerminal() {
        return directive == AgentDirective.COMPLETE
                || directive == AgentDirective.FAIL;
    }
}

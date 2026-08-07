package com.youkeda.assistant.platform.agent.workflow.engine;

import com.youkeda.assistant.platform.agent.workflow.graph.NodeOutcome;

/**
 * 每个节点执行完成后的持久化和观测扩展点。
 */
@FunctionalInterface
public interface AgentStepListener<S> {

    AgentStepListener<Object> NOOP = step -> { };

    void afterStep(AgentStep<S> step);

    record AgentStep<S>(
            String executedNode,
            String checkpointNode,
            NodeOutcome<S> outcome,
            int completedSteps,
            long usedTokens) {
    }

    @SuppressWarnings("unchecked")
    static <S> AgentStepListener<S> noop() {
        return (AgentStepListener<S>) NOOP;
    }
}

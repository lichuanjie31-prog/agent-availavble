package com.youkeda.assistant.platform.agent.workflow.graph;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentEvent;

import java.time.Instant;
import java.util.Objects;

/**
 * 状态图中的一个可独立检查点节点。
 */
public interface AgentNode<S> {

    String id();

    NodeOutcome<S> execute(NodeContext context, S state);

    record NodeContext(
            String taskId,
            AgentEvent event,
            int step,
            Instant startedAt) {

        public NodeContext {
            taskId = Objects.requireNonNull(taskId, "taskId must not be null");
            event = Objects.requireNonNull(event, "event must not be null");
            if (step < 0) {
                throw new IllegalArgumentException("step must not be negative");
            }
            startedAt = Objects.requireNonNull(
                    startedAt, "startedAt must not be null");
        }
    }
}

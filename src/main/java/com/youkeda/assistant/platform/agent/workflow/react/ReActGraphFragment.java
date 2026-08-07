package com.youkeda.assistant.platform.agent.workflow.react;

import com.youkeda.assistant.platform.agent.workflow.graph.AgentGraph;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentNode;

import java.util.Objects;

/**
 * 将 Observe、Reason、Act 节点和循环边装配到业务状态图。
 */
public final class ReActGraphFragment {

    private ReActGraphFragment() {
    }

    public static <S> AgentGraph.Builder<S> addTo(
            AgentGraph.Builder<S> graph,
            AgentNode<S> observe,
            AgentNode<S> reason,
            AgentNode<S> act) {
        Objects.requireNonNull(graph, "graph must not be null");
        Objects.requireNonNull(observe, "observe node must not be null");
        Objects.requireNonNull(reason, "reason node must not be null");
        Objects.requireNonNull(act, "act node must not be null");
        return graph
                .node(observe)
                .node(reason)
                .node(act)
                .edgeOn(observe.id(), reason.id(), 100, ReActSignals.OBSERVED)
                .edgeOn(reason.id(), act.id(), 100, ReActSignals.CALL_TOOLS)
                .edgeOn(reason.id(), observe.id(), 90,
                        ReActSignals.CONTINUE_REASONING)
                .edgeOn(act.id(), observe.id(), 100, ReActSignals.ACTED);
    }
}

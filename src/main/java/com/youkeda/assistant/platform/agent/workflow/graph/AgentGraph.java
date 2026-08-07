package com.youkeda.assistant.platform.agent.workflow.graph;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentExecutionPolicy;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Agent 的不可变业务状态图。
 */
public final class AgentGraph<S> {

    private final String id;
    private final String startNode;
    private final Map<String, AgentNode<S>> nodes;
    private final List<AgentEdge<S>> edges;
    private final AgentExecutionPolicy policy;

    private AgentGraph(Builder<S> builder) {
        id = requireText(builder.id, "graph id must not be blank");
        startNode = requireText(
                builder.startNode, "start node must not be blank");
        nodes = Map.copyOf(builder.nodes);
        edges = List.copyOf(builder.edges);
        policy = Objects.requireNonNull(builder.policy, "policy must not be null");
    }

    public String id() {
        return id;
    }

    public String startNode() {
        return startNode;
    }

    public Collection<AgentNode<S>> nodes() {
        return nodes.values();
    }

    public AgentNode<S> node(String nodeId) {
        return nodes.get(nodeId);
    }

    public List<AgentEdge<S>> edges() {
        return edges;
    }

    public AgentExecutionPolicy policy() {
        return policy;
    }

    public static <S> Builder<S> builder(String id) {
        return new Builder<>(id);
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }

    public static final class Builder<S> {

        private final String id;
        private final Map<String, AgentNode<S>> nodes = new LinkedHashMap<>();
        private final List<AgentEdge<S>> edges = new ArrayList<>();
        private String startNode;
        private AgentExecutionPolicy policy = AgentExecutionPolicy.DEFAULT;

        private Builder(String id) {
            this.id = id;
        }

        public Builder<S> startAt(String nodeId) {
            startNode = nodeId;
            return this;
        }

        public Builder<S> node(AgentNode<S> node) {
            Objects.requireNonNull(node, "node must not be null");
            String nodeId = requireText(node.id(), "node id must not be blank");
            if (nodes.putIfAbsent(nodeId, node) != null) {
                throw new IllegalArgumentException("duplicate node id: " + nodeId);
            }
            return this;
        }

        public Builder<S> edge(AgentEdge<S> edge) {
            edges.add(Objects.requireNonNull(edge, "edge must not be null"));
            return this;
        }

        public Builder<S> edge(String from, String to) {
            return edge(AgentEdge.always(from, to, 0));
        }

        public Builder<S> edgeOn(
                String from, String to, int priority, String signal) {
            return edge(AgentEdge.onSignal(from, to, priority, signal));
        }

        public Builder<S> policy(AgentExecutionPolicy value) {
            policy = Objects.requireNonNull(value, "policy must not be null");
            return this;
        }

        public AgentGraph<S> build() {
            return new AgentGraph<>(this);
        }
    }
}

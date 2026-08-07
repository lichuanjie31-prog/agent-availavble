package com.youkeda.assistant.platform.agent.workflow.engine;

import com.youkeda.assistant.platform.agent.workflow.graph.AgentEdge;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentGraph;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentNode;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/**
 * 在图注册时检查结构错误，同时允许合法循环边。
 */
public final class AgentGraphValidator {

    public void validate(AgentGraph<?> graph) {
        Set<String> nodeIds = new HashSet<>();
        for (AgentNode<?> node : graph.nodes()) {
            nodeIds.add(node.id());
        }
        if (!nodeIds.contains(graph.startNode())) {
            throw new IllegalArgumentException(
                    "start node does not exist: " + graph.startNode());
        }
        for (AgentEdge<?> edge : graph.edges()) {
            requireNode(nodeIds, edge.from(), "edge source");
            requireNode(nodeIds, edge.to(), "edge target");
        }
        Set<String> reachable = reachableNodes(graph, nodeIds);
        if (!reachable.equals(nodeIds)) {
            Set<String> unreachable = new HashSet<>(nodeIds);
            unreachable.removeAll(reachable);
            throw new IllegalArgumentException(
                    "graph contains unreachable nodes: " + unreachable);
        }
    }

    private static Set<String> reachableNodes(
            AgentGraph<?> graph, Set<String> nodeIds) {
        Set<String> visited = new HashSet<>();
        ArrayDeque<String> pending = new ArrayDeque<>();
        pending.add(graph.startNode());
        while (!pending.isEmpty()) {
            String current = pending.removeFirst();
            if (!visited.add(current)) {
                continue;
            }
            graph.edges().stream()
                    .filter(edge -> edge.from().equals(current))
                    .map(AgentEdge::to)
                    .filter(nodeIds::contains)
                    .forEach(pending::addLast);
        }
        return visited;
    }

    private static void requireNode(
            Set<String> nodeIds, String nodeId, String label) {
        if (!nodeIds.contains(nodeId)) {
            throw new IllegalArgumentException(
                    label + " does not exist: " + nodeId);
        }
    }
}

package com.youkeda.assistant.platform.agent.workflow.engine;

import com.youkeda.assistant.platform.agent.workflow.graph.AgentGraph;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * 汇总应用中的所有 Agent 状态图。
 */
@Component
public final class AgentGraphRegistry {

    private static final Pattern VALID_ID = Pattern.compile("[a-z][a-z0-9_]*");
    private final Map<String, AgentGraph<?>> graphs;

    public AgentGraphRegistry(List<AgentGraph<?>> discoveredGraphs) {
        AgentGraphValidator validator = new AgentGraphValidator();
        Map<String, AgentGraph<?>> indexed = new LinkedHashMap<>();
        discoveredGraphs.stream()
                .sorted(java.util.Comparator.comparing(AgentGraph::id))
                .forEach(graph -> register(indexed, graph, validator));
        graphs = Map.copyOf(indexed);
    }

    public Optional<AgentGraph<?>> find(String id) {
        return Optional.ofNullable(graphs.get(id));
    }

    public AgentGraph<?> getRequired(String id) {
        return find(id).orElseThrow(
                () -> new IllegalArgumentException("unknown Agent graph: " + id));
    }

    public Collection<AgentGraph<?>> all() {
        return graphs.values();
    }

    private static void register(
            Map<String, AgentGraph<?>> indexed,
            AgentGraph<?> graph,
            AgentGraphValidator validator) {
        if (!VALID_ID.matcher(graph.id()).matches()) {
            throw new IllegalArgumentException(
                    "graph id must use lowercase snake case: " + graph.id());
        }
        validator.validate(graph);
        if (indexed.putIfAbsent(graph.id(), graph) != null) {
            throw new IllegalStateException("duplicate Agent graph id: " + graph.id());
        }
    }
}

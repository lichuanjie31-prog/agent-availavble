package com.youkeda.assistant.platform.agent.workflow.contract;

import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * 汇总 Spring 容器中的全部 Agent Loop。
 */
@Component
public final class AgentLoopRegistry {

    private static final Pattern VALID_ID = Pattern.compile("[a-z][a-z0-9_]*");

    private final Map<String, AgentLoop> loops;

    public AgentLoopRegistry(List<AgentLoop> loops) {
        Objects.requireNonNull(loops, "loops must not be null");
        Map<String, AgentLoop> indexed = new LinkedHashMap<>();
        loops.stream()
                .sorted(java.util.Comparator.comparing(AgentLoop::id))
                .forEach(loop -> register(indexed, loop));
        this.loops = Map.copyOf(indexed);
    }

    public Optional<AgentLoop> find(String id) {
        return Optional.ofNullable(loops.get(id));
    }

    public AgentLoop getRequired(String id) {
        return find(id).orElseThrow(
                () -> new IllegalArgumentException("Unknown Agent Loop: " + id));
    }

    public Collection<AgentLoop> all() {
        return loops.values();
    }

    private static void register(Map<String, AgentLoop> indexed, AgentLoop loop) {
        Objects.requireNonNull(loop, "Agent Loop must not be null");
        String id = Objects.requireNonNull(loop.id(), "Agent Loop id must not be null");
        if (!VALID_ID.matcher(id).matches()) {
            throw new IllegalArgumentException(
                    "Agent Loop id must use lowercase snake case: " + id);
        }
        AgentLoop existing = indexed.putIfAbsent(id, loop);
        if (existing != null) {
            throw new IllegalStateException("Duplicate Agent Loop id: " + id);
        }
    }
}

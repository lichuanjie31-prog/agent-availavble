package com.youkeda.assistant.platform.agent.workflow.graph;

import java.util.Objects;

/**
 * 状态图中的显式有向边，允许目标节点指回任意前置节点。
 */
public record AgentEdge<S>(
        String from,
        String to,
        int priority,
        Condition<S> condition) {

    public AgentEdge {
        from = requireText(from, "edge from must not be blank");
        to = requireText(to, "edge to must not be blank");
        condition = Objects.requireNonNull(
                condition, "edge condition must not be null");
    }

    public boolean matches(NodeOutcome<S> outcome) {
        return condition.matches(outcome);
    }

    public static <S> AgentEdge<S> always(
            String from, String to, int priority) {
        return new AgentEdge<>(from, to, priority, outcome -> true);
    }

    public static <S> AgentEdge<S> onSignal(
            String from, String to, int priority, String signal) {
        String expected = requireText(signal, "signal must not be blank");
        return new AgentEdge<>(
                from,
                to,
                priority,
                outcome -> expected.equals(outcome.signal()));
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }

    @FunctionalInterface
    public interface Condition<S> {
        boolean matches(NodeOutcome<S> outcome);
    }
}

package com.youkeda.assistant.platform.agent.workflow.graph;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentDirective;

import java.util.Objects;

/**
 * 节点输出。signal 供条件边选择下一节点。
 */
public record NodeOutcome<S>(
        S state,
        AgentDirective directive,
        String signal,
        String output,
        long tokenCost) {

    public NodeOutcome {
        state = Objects.requireNonNull(state, "state must not be null");
        directive = Objects.requireNonNull(
                directive, "directive must not be null");
        signal = Objects.requireNonNullElse(signal, "");
        output = Objects.requireNonNullElse(output, "");
        if (tokenCost < 0) {
            throw new IllegalArgumentException("tokenCost must not be negative");
        }
    }

    public static <S> NodeOutcome<S> continueWith(S state, String signal) {
        return new NodeOutcome<>(state, AgentDirective.CONTINUE, signal, "", 0);
    }

    public static <S> NodeOutcome<S> continueWith(
            S state, String signal, long tokenCost) {
        return new NodeOutcome<>(
                state, AgentDirective.CONTINUE, signal, "", tokenCost);
    }

    public static <S> NodeOutcome<S> waitForInput(S state, String output) {
        return new NodeOutcome<>(
                state, AgentDirective.WAIT_INPUT, "", output, 0);
    }

    public static <S> NodeOutcome<S> waitForApproval(S state, String output) {
        return new NodeOutcome<>(
                state, AgentDirective.WAIT_APPROVAL, "", output, 0);
    }

    public static <S> NodeOutcome<S> retryLater(S state, String output) {
        return new NodeOutcome<>(
                state, AgentDirective.RETRY_LATER, "", output, 0);
    }

    public static <S> NodeOutcome<S> complete(
            S state, String output, long tokenCost) {
        return new NodeOutcome<>(
                state, AgentDirective.COMPLETE, "", output, tokenCost);
    }

    public static <S> NodeOutcome<S> fail(S state, String output) {
        return new NodeOutcome<>(
                state, AgentDirective.FAIL, "", output, 0);
    }
}

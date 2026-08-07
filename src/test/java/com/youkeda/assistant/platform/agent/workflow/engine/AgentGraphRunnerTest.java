package com.youkeda.assistant.platform.agent.workflow.engine;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentDirective;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentEvent;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentExecutionPolicy;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentGraph;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentNode;
import com.youkeda.assistant.platform.agent.workflow.graph.NodeOutcome;
import com.youkeda.assistant.platform.agent.workflow.react.ReActGraphFragment;
import com.youkeda.assistant.platform.agent.workflow.react.ReActSignals;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgentGraphRunnerTest {

    private final AgentGraphRunner runner = new AgentGraphRunner();
    private final AgentEvent event = AgentEvent.userMessage(
            "account:user", "研究 Agent Runtime", Map.of());

    @Test
    void followsExplicitReactCycleUntilReasoningCompletes() {
        AgentNode<ResearchState> observe = node("observe", (context, state) ->
                NodeOutcome.continueWith(state.observed(), ReActSignals.OBSERVED));
        AgentNode<ResearchState> reason = node("reason", (context, state) -> {
            if (state.toolCalls() >= 2) {
                return NodeOutcome.complete(state, "资料已经充足", 80);
            }
            return NodeOutcome.continueWith(
                    state, ReActSignals.CALL_TOOLS, 120);
        });
        AgentNode<ResearchState> act = node("act", (context, state) ->
                NodeOutcome.continueWith(state.acted(), ReActSignals.ACTED));

        AgentGraph.Builder<ResearchState> builder =
                AgentGraph.<ResearchState>builder("research")
                        .startAt("observe");
        AgentGraph<ResearchState> graph = ReActGraphFragment
                .addTo(builder, observe, reason, act)
                .build();

        var result = runner.run(
                graph, "task-1", event, new ResearchState(0, 0));

        assertEquals(AgentDirective.COMPLETE, result.directive());
        assertEquals("reason", result.currentNode());
        assertEquals(2, result.state().toolCalls());
        assertEquals(3, result.state().observations());
        assertEquals(8, result.executedSteps());
        assertEquals(320, result.usedTokens());
    }

    @Test
    void resumesWaitingNodeWithASecondEvent() {
        AgentNode<DialogueState> clarify = node("clarify", (context, state) -> {
            if (context.event().input().isBlank()) {
                return NodeOutcome.waitForInput(state, "请补充主题");
            }
            return NodeOutcome.continueWith(
                    new DialogueState(context.event().input()), "ready");
        });
        AgentNode<DialogueState> finish = node("finish", (context, state) ->
                NodeOutcome.complete(state, state.topic(), 0));
        AgentGraph<DialogueState> graph = AgentGraph
                .<DialogueState>builder("dialogue")
                .startAt("clarify")
                .node(clarify)
                .node(finish)
                .edgeOn("clarify", "finish", 100, "ready")
                .build();

        var waiting = runner.run(graph, "task-2",
                AgentEvent.userMessage("account:user", "", Map.of()),
                new DialogueState(""));
        var completed = runner.resume(graph, "task-2", event,
                waiting.state(), waiting.currentNode(),
                waiting.executedSteps(), waiting.usedTokens());

        assertEquals(AgentDirective.WAIT_INPUT, waiting.directive());
        assertEquals(AgentDirective.COMPLETE, completed.directive());
        assertEquals("研究 Agent Runtime", completed.output());
    }

    @Test
    void stopsAnUnboundedCycleAtTheConfiguredLimit() {
        AgentNode<Integer> first = node("first", (context, state) ->
                NodeOutcome.continueWith(state + 1, "next"));
        AgentNode<Integer> second = node("second", (context, state) ->
                NodeOutcome.continueWith(state + 1, "next"));
        AgentGraph<Integer> graph = AgentGraph.<Integer>builder("bounded")
                .startAt("first")
                .node(first)
                .node(second)
                .edgeOn("first", "second", 100, "next")
                .edgeOn("second", "first", 100, "next")
                .policy(new AgentExecutionPolicy(
                        5, 1_000, Duration.ofSeconds(5), 5))
                .build();

        var result = runner.run(graph, "task-3", event, 0);

        assertEquals(AgentDirective.FAIL, result.directive());
        assertEquals(5, result.executedSteps());
        assertTrue(result.output().contains("maximum Agent steps"));
    }

    @Test
    void rejectsAnEdgeThatTargetsAnUnknownNode() {
        AgentGraph<Integer> graph = AgentGraph.<Integer>builder("invalid")
                .startAt("first")
                .node(node("first", (context, state) ->
                        NodeOutcome.continueWith(state, "next")))
                .edgeOn("first", "missing", 100, "next")
                .build();

        assertThrows(IllegalArgumentException.class,
                () -> new AgentGraphValidator().validate(graph));
    }

    private static <S> AgentNode<S> node(
            String id, NodeBehavior<S> behavior) {
        return new AgentNode<>() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public NodeOutcome<S> execute(NodeContext context, S state) {
                return behavior.execute(context, state);
            }
        };
    }

    private record ResearchState(int observations, int toolCalls) {

        private ResearchState observed() {
            return new ResearchState(observations + 1, toolCalls);
        }

        private ResearchState acted() {
            return new ResearchState(observations, toolCalls + 1);
        }
    }

    private record DialogueState(String topic) {
    }

    @FunctionalInterface
    private interface NodeBehavior<S> {
        NodeOutcome<S> execute(AgentNode.NodeContext context, S state);
    }
}

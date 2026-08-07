package com.youkeda.assistant.platform.agent.workflow.engine;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentDirective;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentEvent;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentExecutionPolicy;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentRunResult;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentEdge;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentGraph;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentNode;
import com.youkeda.assistant.platform.agent.workflow.graph.NodeOutcome;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 执行 Agent 状态图并沿显式条件边持续推进。
 */
@Component
@Deprecated
public final class AgentGraphRunner {

    private final Clock clock;

    public AgentGraphRunner() {
        this(Clock.systemUTC());
    }

    AgentGraphRunner(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public <S> AgentRunResult<S> run(
            AgentGraph<S> graph,
            String taskId,
            AgentEvent event,
            S initialState) {
        return resume(graph, taskId, event, initialState,
                graph.startNode(), 0, 0, AgentStepListener.noop());
    }

    public <S> AgentRunResult<S> resume(
            AgentGraph<S> graph,
            String taskId,
            AgentEvent event,
            S initialState,
            String currentNode,
            int completedSteps,
            long usedTokens) {
        return resume(graph, taskId, event, initialState, currentNode,
                completedSteps, usedTokens, AgentStepListener.noop());
    }

    public <S> AgentRunResult<S> resume(
            AgentGraph<S> graph,
            String taskId,
            AgentEvent event,
            S initialState,
            String currentNode,
            int completedSteps,
            long usedTokens,
            AgentStepListener<S> stepListener) {
        Objects.requireNonNull(graph, "graph must not be null");
        Objects.requireNonNull(event, "event must not be null");
        Objects.requireNonNull(initialState, "state must not be null");
        Objects.requireNonNull(stepListener, "stepListener must not be null");
        AgentGraphValidator validator = new AgentGraphValidator();
        validator.validate(graph);

        AgentExecutionPolicy policy = graph.policy();
        Instant startedAt = clock.instant();
        Instant deadline = startedAt.plus(policy.timeout());
        Map<String, Integer> visits = new HashMap<>();
        String nodeId = currentNode;
        S state = initialState;
        int steps = completedSteps;
        long tokens = usedTokens;

        while (true) {
            AgentRunResult<S> limit = checkLimits(
                    policy, nodeId, state, steps, tokens, deadline, visits);
            if (limit != null) {
                return limit;
            }

            AgentNode<S> node = graph.node(nodeId);
            if (node == null) {
                return failed(nodeId, state, steps, tokens,
                        "current node does not exist: " + nodeId);
            }

            NodeOutcome<S> outcome;
            try {
                outcome = Objects.requireNonNull(
                        node.execute(new AgentNode.NodeContext(
                                taskId, event, steps, startedAt), state),
                        "node outcome must not be null");
            } catch (RuntimeException error) {
                return failed(nodeId, state, steps, tokens,
                        "node execution failed: " + safeMessage(error));
            }

            steps++;
            tokens += outcome.tokenCost();
            state = outcome.state();
            visits.merge(nodeId, 1, Integer::sum);
            if (outcome.directive() != AgentDirective.CONTINUE) {
                stepListener.afterStep(new AgentStepListener.AgentStep<>(
                        nodeId, nodeId, outcome, steps, tokens));
                return new AgentRunResult<>(outcome.directive(), nodeId, state,
                        outcome.output(), steps, tokens);
            }

            Selection<S> selection = selectEdge(graph, nodeId, outcome);
            if (selection.error() != null) {
                return failed(nodeId, state, steps, tokens, selection.error());
            }
            String nextNode = selection.edge().to();
            stepListener.afterStep(new AgentStepListener.AgentStep<>(
                    nodeId, nextNode, outcome, steps, tokens));
            nodeId = nextNode;
        }
    }

    private <S> AgentRunResult<S> checkLimits(
            AgentExecutionPolicy policy,
            String nodeId,
            S state,
            int steps,
            long tokens,
            Instant deadline,
            Map<String, Integer> visits) {
        if (steps >= policy.maxSteps()) {
            return failed(nodeId, state, steps, tokens,
                    "maximum Agent steps reached");
        }
        if (tokens >= policy.tokenBudget()) {
            return failed(nodeId, state, steps, tokens,
                    "Agent token budget exhausted");
        }
        if (!clock.instant().isBefore(deadline)) {
            return failed(nodeId, state, steps, tokens,
                    "Agent execution timed out");
        }
        if (visits.getOrDefault(nodeId, 0) >= policy.maxNodeVisits()) {
            return failed(nodeId, state, steps, tokens,
                    "maximum visits reached for node: " + nodeId);
        }
        return null;
    }

    private static <S> Selection<S> selectEdge(
            AgentGraph<S> graph,
            String nodeId,
            NodeOutcome<S> outcome) {
        List<AgentEdge<S>> matches = graph.edges().stream()
                .filter(edge -> edge.from().equals(nodeId))
                .filter(edge -> edge.matches(outcome))
                .sorted(Comparator.comparingInt(AgentEdge<S>::priority).reversed())
                .toList();
        if (matches.isEmpty()) {
            return Selection.failure(
                    "no edge matched node " + nodeId
                            + " with signal " + outcome.signal());
        }
        if (matches.size() > 1
                && matches.get(0).priority() == matches.get(1).priority()) {
            return Selection.failure(
                    "multiple edges matched node " + nodeId
                            + " at priority " + matches.get(0).priority());
        }
        return Selection.success(matches.get(0));
    }

    private static <S> AgentRunResult<S> failed(
            String nodeId,
            S state,
            int steps,
            long tokens,
            String output) {
        return new AgentRunResult<>(AgentDirective.FAIL, nodeId, state,
                output, steps, tokens);
    }

    private static String safeMessage(RuntimeException error) {
        return error.getMessage() == null
                ? error.getClass().getSimpleName() : error.getMessage();
    }

    private record Selection<S>(AgentEdge<S> edge, String error) {

        private static <S> Selection<S> success(AgentEdge<S> edge) {
            return new Selection<>(edge, null);
        }

        private static <S> Selection<S> failure(String error) {
            return new Selection<>(null, error);
        }
    }
}

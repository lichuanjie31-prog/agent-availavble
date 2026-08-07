package com.youkeda.assistant.platform.agent.runtime.internal;

import com.youkeda.assistant.platform.agent.checkpoint.AgentCheckpoint;
import com.youkeda.assistant.platform.agent.checkpoint.CheckpointStore;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import com.youkeda.assistant.platform.agent.model.RunContext;
import com.youkeda.assistant.platform.agent.runtime.AgentDefinition;
import com.youkeda.assistant.platform.agent.runtime.AgentRuntime;
import com.youkeda.assistant.platform.agent.runtime.PendingAction;
import com.youkeda.assistant.platform.agent.runtime.ResumeCommand;
import com.youkeda.assistant.platform.agent.runtime.ExitCondition;
import com.youkeda.assistant.platform.agent.runtime.RuntimeGuardrail;
import org.springframework.beans.factory.annotation.Autowired;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** 唯一生产 Runtime 门面，负责时限、检查点、恢复和追踪。 */
@Component
public final class UnifiedAgentRuntime implements AgentRuntime, AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(UnifiedAgentRuntime.class);

    private final Map<String, AgentRuntimeHandler> handlers;
    private final AgentLoopRuntimeAdapter agentLoops;
    private final CheckpointStore checkpoints;
    private final Duration checkpointTtl;
    private final ExitCondition exitCondition;
    private final List<RuntimeGuardrail> guardrails;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    @Autowired
    public UnifiedAgentRuntime(List<AgentRuntimeHandler> handlers,
                               AgentLoopRuntimeAdapter agentLoops,
                               CheckpointStore checkpoints,
                               @Value("${agent.runtime.checkpoint-ttl-seconds:900}") long ttlSeconds,
                               ExitCondition exitCondition,
                               List<RuntimeGuardrail> guardrails) {
        Map<String, AgentRuntimeHandler> indexed = new LinkedHashMap<>();
        if (handlers != null) {
            handlers.forEach(handler -> {
                if (indexed.putIfAbsent(handler.agentId(), handler) != null) {
                    throw new IllegalStateException("Duplicate Runtime handler: " + handler.agentId());
                }
            });
        }
        this.handlers = Map.copyOf(indexed);
        this.agentLoops = agentLoops;
        this.checkpoints = checkpoints;
        this.checkpointTtl = Duration.ofSeconds(Math.max(1, ttlSeconds));
        this.exitCondition = exitCondition;
        this.guardrails = guardrails == null ? List.of() : List.copyOf(guardrails);
    }

    UnifiedAgentRuntime(List<AgentRuntimeHandler> handlers,
                        AgentLoopRuntimeAdapter agentLoops,
                        CheckpointStore checkpoints,
                        long ttlSeconds) {
        this(handlers, agentLoops, checkpoints, ttlSeconds,
                new StandardExitCondition(), List.of());
    }

    UnifiedAgentRuntime(List<AgentRuntimeHandler> handlers,
                        AgentLoopRuntimeAdapter agentLoops,
                        CheckpointStore checkpoints,
                        long ttlSeconds,
                        List<RuntimeGuardrail> guardrails) {
        this(handlers, agentLoops, checkpoints, ttlSeconds,
                new StandardExitCondition(), guardrails);
    }

    @Override
    public AgentResult run(AgentDefinition definition,
                           AgentRequest request,
                           RunContext context) {
        long timingStartedAt = System.nanoTime();
        AgentResult blocked = guardrailResult(RuntimeGuardrail.Stage.INPUT, request, null);
        if (blocked != null) return blocked;
        long inputGuardrailCost = elapsedMillis(timingStartedAt);
        AgentRuntimeHandler handler = handlers.get(definition.agentId());
        long handlerStartedAt = System.nanoTime();
        RuntimeExecution execution = enforceStepLimit(definition, executeWithin(definition, request,
                () -> handler != null
                        ? handler.run(definition, request, context)
                        : agentLoops.run(definition, request, context)));
        long handlerCost = elapsedMillis(handlerStartedAt);
        AgentResult result = execution.result();
        long outputStartedAt = System.nanoTime();
        AgentResult outputBlocked = guardrailResult(
                RuntimeGuardrail.Stage.FINAL_OUTPUT, request, result);
        result = outputBlocked == null
                ? checkpointIfPending(definition, request, execution) : outputBlocked;
        log.info("agent_runtime_timing requestId={} runId={} agent={} input_guardrail_cost_ms={} "
                        + "handler_cost_ms={} output_checkpoint_cost_ms={} total_cost_ms={}",
                request.requestId(), context.runId(), definition.agentId(), inputGuardrailCost,
                handlerCost, elapsedMillis(outputStartedAt), elapsedMillis(timingStartedAt));
        trace(request, definition, execution, result, timingStartedAt);
        return result;
    }

    @Override
    public AgentResult resume(String checkpointId,
                              ResumeCommand command,
                              RunContext context) {
        long started = System.nanoTime();
        CheckpointStore.Claim claim = checkpoints.claim(checkpointId, command.commandId());
        if (claim.status() == CheckpointStore.ClaimStatus.DUPLICATE) {
            return claim.previousResult();
        }
        if (claim.status() != CheckpointStore.ClaimStatus.CLAIMED) {
            return error(AgentResult.ErrorCode.INVALID_INPUT,
                    "检查点不可用、已过期或正在处理。", false);
        }
        AgentCheckpoint checkpoint = claim.checkpoint();
        if (!owns(checkpoint, command)) {
            AgentResult denied = error(AgentResult.ErrorCode.INVALID_INPUT,
                    "无权恢复该检查点。", false);
            checkpoints.complete(checkpointId, command.commandId(), denied);
            return denied;
        }
        if (command.decision() == ResumeCommand.Decision.REJECT
                || command.decision() == ResumeCommand.Decision.CANCEL) {
            AgentResult cancelled = new AgentResult.TextResult("操作已取消。");
            checkpoints.complete(checkpointId, command.commandId(), cancelled);
            return cancelled;
        }
        AgentRuntimeHandler handler = handlers.get(checkpoint.definition().agentId());
        AgentRequest resumed = resumedRequest(checkpoint, command, context);
        RuntimeExecution execution = enforceStepLimit(checkpoint.definition(),
                executeWithin(checkpoint.definition(), resumed,
                () -> handler != null
                        ? handler.resume(checkpoint, command, context)
                        : agentLoops.run(checkpoint.definition(), resumed, context)));
        AgentResult result = checkpointIfPending(
                checkpoint.definition(), resumed, execution);
        checkpoints.complete(checkpointId, command.commandId(), result);
        trace(resumed, checkpoint.definition(), execution, result, started);
        return result;
    }

    private RuntimeExecution executeWithin(AgentDefinition definition,
                                           AgentRequest request,
                                           java.util.concurrent.Callable<RuntimeExecution> task) {
        var future = executor.submit(task);
        try {
            return future.get(definition.timeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException error) {
            future.cancel(true);
            return failedExecution(definition, request, AgentResult.ErrorCode.TIMEOUT,
                    "Agent 执行超时。", "TIMEOUT");
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            return failedExecution(definition, request, AgentResult.ErrorCode.INTERNAL_ERROR,
                    "Agent 执行已中断。", "INTERRUPTED");
        } catch (ExecutionException error) {
            log.error("Agent execution failed: agentId={}, requestId={}",
                    definition.agentId(), request.requestId(), error.getCause());
            return failedExecution(definition, request, AgentResult.ErrorCode.INTERNAL_ERROR,
                    "Agent 执行失败。", "UNHANDLED_FAILURE");
        }
    }

    private AgentResult checkpointIfPending(AgentDefinition definition,
                                            AgentRequest request,
                                            RuntimeExecution execution) {
        PendingAction pending = execution.state().pendingAction();
        if (pending == null || definition.checkpointPolicy()
                == AgentDefinition.CheckpointPolicy.NONE) return execution.result();
        String checkpointId = UUID.randomUUID().toString();
        Instant now = Instant.now();
        checkpoints.save(new AgentCheckpoint(checkpointId, definition, request,
                execution.state(), pending, now, now.plus(checkpointTtl)));
        if (execution.result() instanceof AgentResult.MissingInformationResult missing) {
            return new AgentResult.MissingInformationResult(
                    missing.prompt(), missing.missingFields(), checkpointId);
        }
        if (execution.result() instanceof AgentResult.PendingApprovalResult approval) {
            return new AgentResult.PendingApprovalResult(approval.prompt(), approval.approvalId(),
                    approval.details(), checkpointId);
        }
        return execution.result();
    }

    private RuntimeExecution failedExecution(AgentDefinition definition,
                                             AgentRequest request,
                                             AgentResult.ErrorCode code,
                                             String message,
                                             String reason) {
        AgentResult result = error(code, message, true);
        var state = new com.youkeda.assistant.platform.agent.runtime.AgentState(
                request.context().runId(), definition.agentId(), request.userId(),
                request.conversationId(), 0, request.context().runId() + ":0",
                code == AgentResult.ErrorCode.TIMEOUT
                ? com.youkeda.assistant.platform.agent.runtime.AgentState.RunStatus.TIMED_OUT
                : com.youkeda.assistant.platform.agent.runtime.AgentState.RunStatus.FAILED,
                request.content(), List.of(), "", definition.defaultTools(), null,
                Map.of(), result, request.context().startedAt());
        return new RuntimeExecution(state, result, 0, 0, reason);
    }

    private RuntimeExecution enforceStepLimit(AgentDefinition definition,
                                              RuntimeExecution execution) {
        ExitCondition.ExitDecision decision = exitCondition.evaluate(
                execution.state(), definition);
        if (!"MAX_STEPS".equals(decision.reason())) return execution;
        AgentRequest request = new AgentRequest(execution.state().runId(),
                execution.state().conversationId(), execution.state().userId(),
                execution.state().input(), Map.of(), new RunContext(
                execution.state().runId(), execution.state().conversationId(),
                execution.state().startedAt(), Map.of()));
        return failedExecution(definition, request, AgentResult.ErrorCode.INTERNAL_ERROR,
                "Agent 已达到最大执行步数。", "MAX_STEPS");
    }

    private static boolean owns(AgentCheckpoint checkpoint, ResumeCommand command) {
        return checkpoint.request().userId().equals(command.userId())
                && checkpoint.request().conversationId().equals(command.conversationId())
                && checkpoint.request().context().runId().equals(command.runId());
    }

    private static AgentRequest resumedRequest(AgentCheckpoint checkpoint,
                                               ResumeCommand command,
                                               RunContext context) {
        AgentRequest previous = checkpoint.request();
        return new AgentRequest(command.commandId(), previous.conversationId(), previous.userId(),
                command.content() == null ? previous.content() : command.content(),
                previous.attributes(), context);
    }

    private static AgentResult.ErrorResult error(AgentResult.ErrorCode code,
                                                 String message,
                                                 boolean retryable) {
        return new AgentResult.ErrorResult(code, message, retryable);
    }

    private static long elapsedMillis(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }

    private AgentResult guardrailResult(RuntimeGuardrail.Stage stage,
                                        AgentRequest request,
                                        AgentResult result) {
        for (RuntimeGuardrail guardrail : guardrails) {
            RuntimeGuardrail.GuardrailDecision decision =
                    guardrail.evaluate(stage, request, result);
            if (!decision.allowed()) {
                return error(AgentResult.ErrorCode.INVALID_INPUT,
                        decision.safeMessage(), false);
            }
        }
        return null;
    }

    private static void trace(AgentRequest request, AgentDefinition definition,
                              RuntimeExecution execution, AgentResult result, long started) {
        log.info("agent_runtime_trace requestId={} runId={} conversationId={} agent={} intent={} "
                        + "skill={} tools={} durationMs={} modelCalls={} toolCalls={} exit={} result={}",
                request.requestId(), request.context().runId(), request.conversationId(),
                definition.agentId(), request.attributes().getOrDefault("intent", "unknown"),
                execution.state().selectedSkillId(), execution.state().allowedTools(),
                (System.nanoTime() - started) / 1_000_000,
                execution.modelCallCount(), execution.toolCallCount(),
                execution.exitReason(), result.getClass().getSimpleName());
    }

    @Override
    public void close() { executor.close(); }
}

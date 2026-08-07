package com.youkeda.assistant.platform.agent.runtime.internal;

import com.youkeda.assistant.infrastructure.persistence.checkpoint.InMemoryCheckpointStore;
import com.youkeda.assistant.platform.agent.checkpoint.AgentCheckpoint;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import com.youkeda.assistant.platform.agent.model.RunContext;
import com.youkeda.assistant.platform.agent.runtime.AgentDefinition;
import com.youkeda.assistant.platform.agent.runtime.AgentState;
import com.youkeda.assistant.platform.agent.runtime.PendingAction;
import com.youkeda.assistant.platform.agent.runtime.ResumeCommand;
import com.youkeda.assistant.platform.agent.runtime.RuntimeGuardrail;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UnifiedAgentRuntimeTest {

    @Test
    void requestEntersRuntimeWithDefinitionAllowedTools() {
        RecordingHandler handler = new RecordingHandler("pilot", Mode.COMPLETE);
        try (var runtime = runtime(handler)) {
            AgentResult result = runtime.run(definition("pilot", 4, Duration.ofSeconds(1)),
                    request("run-1", "conversation-1", "user-1"),
                    context("run-1", "conversation-1"));
            assertInstanceOf(AgentResult.TextResult.class, result);
            assertEquals(Set.of("calculateExpression"), handler.allowedTools);
            assertEquals(1, handler.runCount.get());
        }
    }

    @Test
    void maxStepsAndTimeoutAlwaysTerminate() {
        RecordingHandler tooManySteps = new RecordingHandler("steps", Mode.TOO_MANY_STEPS);
        try (var runtime = runtime(tooManySteps)) {
            var result = assertInstanceOf(AgentResult.ErrorResult.class,
                    runtime.run(definition("steps", 2, Duration.ofSeconds(1)),
                            request("run-1", "conversation-1", "user-1"),
                            context("run-1", "conversation-1")));
            assertTrue(result.safeMessage().contains("最大执行步数"));
        }

        RecordingHandler slow = new RecordingHandler("slow", Mode.SLOW);
        try (var runtime = runtime(slow)) {
            var result = assertInstanceOf(AgentResult.ErrorResult.class,
                    runtime.run(definition("slow", 4, Duration.ofMillis(30)),
                            request("run-2", "conversation-2", "user-2"),
                            context("run-2", "conversation-2")));
            assertEquals(AgentResult.ErrorCode.TIMEOUT, result.code());
        }
    }

    @Test
    void missingInformationCreatesCheckpointAndResumesCorrectHandler() {
        RecordingHandler handler = new RecordingHandler("pending", Mode.MISSING);
        try (var runtime = runtime(handler)) {
            var pending = assertInstanceOf(AgentResult.MissingInformationResult.class,
                    runtime.run(definition("pending", 4, Duration.ofSeconds(1)),
                            request("run-1", "conversation-1", "user-1"),
                            context("run-1", "conversation-1")));
            assertFalse(pending.checkpointId().isBlank());
            AgentResult resumed = runtime.resume(pending.checkpointId(),
                    command("command-1", "user-1", "conversation-1", "run-1"),
                    context("resume-run", "conversation-1"));
            assertEquals("resumed", ((AgentResult.TextResult) resumed).text());
            assertEquals(1, handler.resumeCount.get());
        }
    }

    @Test
    void approvalResumeIsOwnedAndIdempotent() {
        RecordingHandler handler = new RecordingHandler("approval", Mode.APPROVAL);
        try (var runtime = runtime(handler)) {
            var pending = assertInstanceOf(AgentResult.PendingApprovalResult.class,
                    runtime.run(definition("approval", 4, Duration.ofSeconds(1)),
                            request("run-1", "conversation-1", "user-1"),
                            context("run-1", "conversation-1")));
            var denied = assertInstanceOf(AgentResult.ErrorResult.class,
                    runtime.resume(pending.checkpointId(),
                            command("attacker", "user-2", "conversation-1", "run-1"),
                            context("resume-run", "conversation-1")));
            assertEquals(AgentResult.ErrorCode.INVALID_INPUT, denied.code());

            ResumeCommand approved = command(
                    "approval-command", "user-1", "conversation-1", "run-1");
            AgentResult first = runtime.resume(pending.checkpointId(), approved,
                    context("resume-run", "conversation-1"));
            AgentResult duplicate = runtime.resume(pending.checkpointId(), approved,
                    context("resume-run", "conversation-1"));
            assertEquals(first, duplicate);
            assertEquals(1, handler.resumeCount.get());
        }
    }

    @Test
    void inputGuardrailStopsHandlerExecution() {
        RecordingHandler handler = new RecordingHandler("guarded", Mode.COMPLETE);
        RuntimeGuardrail blocker = (stage, request, result) ->
                stage == RuntimeGuardrail.Stage.INPUT
                        ? RuntimeGuardrail.GuardrailDecision.block("blocked")
                        : RuntimeGuardrail.GuardrailDecision.allow();
        try (var runtime = new UnifiedAgentRuntime(List.of(handler),
                new AgentLoopRuntimeAdapter(List.of()), new InMemoryCheckpointStore(),
                60, List.of(blocker))) {
            var result = assertInstanceOf(AgentResult.ErrorResult.class,
                    runtime.run(definition("guarded", 4, Duration.ofSeconds(1)),
                            request("run-1", "conversation-1", "user-1"),
                            context("run-1", "conversation-1")));
            assertEquals("blocked", result.safeMessage());
            assertEquals(0, handler.runCount.get());
        }
    }

    @Test
    void concurrentConversationsKeepIndependentState() {
        AgentRuntimeHandler handler = new AgentRuntimeHandler() {
            @Override public String agentId() { return "parallel"; }

            @Override
            public RuntimeExecution run(AgentDefinition definition, AgentRequest request,
                                        RunContext context) {
                AgentResult result = new AgentResult.TextResult(request.conversationId());
                AgentState state = new AgentState(context.runId(), definition.agentId(),
                        request.userId(), request.conversationId(), 1, context.runId() + ":1",
                        AgentState.RunStatus.COMPLETED, request.content(), List.of(), "",
                        definition.defaultTools(), null, Map.of(), result, context.startedAt());
                return new RuntimeExecution(state, result, 0, 0, "COMPLETED");
            }
        };
        try (var runtime = new UnifiedAgentRuntime(List.of(handler),
                new AgentLoopRuntimeAdapter(List.of()), new InMemoryCheckpointStore(), 60)) {
            var first = CompletableFuture.supplyAsync(() -> runtime.run(
                    definition("parallel", 4, Duration.ofSeconds(1)),
                    request("run-a", "conversation-a", "user-a"),
                    context("run-a", "conversation-a")));
            var second = CompletableFuture.supplyAsync(() -> runtime.run(
                    definition("parallel", 4, Duration.ofSeconds(1)),
                    request("run-b", "conversation-b", "user-b"),
                    context("run-b", "conversation-b")));
            assertEquals("conversation-a", ((AgentResult.TextResult) first.join()).text());
            assertEquals("conversation-b", ((AgentResult.TextResult) second.join()).text());
        }
    }

    @Test
    void duplicateRuntimeHandlerIdsFailFast() {
        RecordingHandler first = new RecordingHandler("duplicate", Mode.COMPLETE);
        RecordingHandler second = new RecordingHandler("duplicate", Mode.COMPLETE);
        assertThrows(IllegalStateException.class, () -> new UnifiedAgentRuntime(
                List.of(first, second), new AgentLoopRuntimeAdapter(List.of()),
                new InMemoryCheckpointStore(), 60));
    }

    private static UnifiedAgentRuntime runtime(RecordingHandler handler) {
        return new UnifiedAgentRuntime(List.of(handler),
                new AgentLoopRuntimeAdapter(List.of()), new InMemoryCheckpointStore(), 60);
    }

    private static AgentDefinition definition(String id, int maxSteps, Duration timeout) {
        return new AgentDefinition(id, AgentDefinition.ExecutionKind.AGENT, "", maxSteps,
                timeout, Set.of(), Set.of("calculateExpression"),
                AgentDefinition.CheckpointPolicy.ON_PENDING);
    }

    private static AgentRequest request(String runId, String conversationId, String userId) {
        RunContext context = context(runId, conversationId);
        return new AgentRequest("request-" + runId, conversationId, userId,
                new AgentRequest.TextContent("hello"), Map.of(), context);
    }

    private static RunContext context(String runId, String conversationId) {
        return new RunContext(runId, conversationId, Instant.now(), Map.of());
    }

    private static ResumeCommand command(String id, String userId,
                                         String conversationId, String runId) {
        return new ResumeCommand(id, userId, conversationId, runId,
                ResumeCommand.Decision.APPROVE, new AgentRequest.TextContent("continue"));
    }

    private enum Mode { COMPLETE, MISSING, APPROVAL, TOO_MANY_STEPS, SLOW }

    private static final class RecordingHandler implements AgentRuntimeHandler {
        private final String id;
        private final Mode mode;
        private final AtomicInteger runCount = new AtomicInteger();
        private final AtomicInteger resumeCount = new AtomicInteger();
        private Set<String> allowedTools = Set.of();

        private RecordingHandler(String id, Mode mode) {
            this.id = id;
            this.mode = mode;
        }

        @Override public String agentId() { return id; }

        @Override
        public RuntimeExecution run(AgentDefinition definition,
                                    AgentRequest request,
                                    RunContext context) {
            runCount.incrementAndGet();
            allowedTools = definition.defaultTools();
            if (mode == Mode.SLOW) {
                try { Thread.sleep(1_000); }
                catch (InterruptedException error) { Thread.currentThread().interrupt(); }
            }
            AgentResult result;
            PendingAction pending = null;
            AgentState.RunStatus status = AgentState.RunStatus.COMPLETED;
            int step = mode == Mode.TOO_MANY_STEPS ? 3 : 1;
            if (mode == Mode.MISSING) {
                result = new AgentResult.MissingInformationResult("more", Set.of("topic"));
                pending = new PendingAction.MissingInformation("more", Set.of("topic"));
                status = AgentState.RunStatus.WAITING_INPUT;
            } else if (mode == Mode.APPROVAL) {
                result = new AgentResult.PendingApprovalResult("approve", "approval-1", Map.of());
                pending = new PendingAction.PendingApproval(
                        "approve", "approval-1", Set.of("call-1"), Map.of());
                status = AgentState.RunStatus.WAITING_APPROVAL;
            } else {
                result = new AgentResult.TextResult("done");
            }
            return execution(definition, request, result, pending, status, step);
        }

        @Override
        public RuntimeExecution resume(AgentCheckpoint checkpoint,
                                       ResumeCommand command,
                                       RunContext context) {
            resumeCount.incrementAndGet();
            AgentResult result = new AgentResult.TextResult("resumed");
            return execution(checkpoint.definition(), checkpoint.request(), result,
                    null, AgentState.RunStatus.COMPLETED, 2);
        }

        private static RuntimeExecution execution(
                AgentDefinition definition, AgentRequest request, AgentResult result,
                PendingAction pending, AgentState.RunStatus status, int step) {
            AgentState state = new AgentState(request.context().runId(), definition.agentId(),
                    request.userId(), request.conversationId(), step,
                    request.context().runId() + ":" + step, status, request.content(),
                    List.of(), "skill", definition.defaultTools(), pending,
                    Map.of(), result, request.context().startedAt());
            return new RuntimeExecution(state, result, 1, 0, status.name());
        }
    }
}

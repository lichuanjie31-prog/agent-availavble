package com.youkeda.assistant.platform.agent.runtime.task;

import com.youkeda.assistant.platform.agent.trace.AgentTraceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AgentTaskServiceTest {

    private static final Instant NOW = Instant.parse("2026-07-28T08:00:00Z");

    @Mock
    private AgentTaskRepository repository;

    @Mock
    private AgentTraceService traceService;

    private AgentTaskService service;

    @BeforeEach
    void setUp() {
        service = serviceAt(NOW);
        when(repository.save(any(AgentTask.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createsTaskWithExplicitExecutionBoundaries() {
        AgentTask task = service.create(
                "smart_briefing",
                "生成 Kimi 产品进展简报",
                new AgentTaskPolicy(8, 4_000, Duration.ofMinutes(3)),
                "{\"phase\":\"clarify\"}");

        assertEquals(AgentTask.Status.RUNNING, task.getStatus());
        assertEquals(8, task.getMaxSteps());
        assertEquals(4_000, task.getTokenBudget());
        assertEquals(NOW.plus(Duration.ofMinutes(3)), task.getDeadline());
    }

    @Test
    void stopsAndKeepsCheckpointAtMaximumStep() {
        AgentTask task = createTask(new AgentTaskPolicy(1, 1_000, Duration.ofMinutes(3)));
        when(repository.findById(task.getId())).thenReturn(Optional.of(task));

        AgentTask result = service.advance(task.getId(), 100, "collected");

        assertEquals(AgentTask.Status.STOPPED, result.getStatus());
        assertEquals("达到最大步数", result.getStopReason());
        assertEquals("collected", result.getCheckpoint());
    }

    @Test
    void stopsWhenTokenBudgetIsExhausted() {
        AgentTask task = createTask(new AgentTaskPolicy(5, 100, Duration.ofMinutes(3)));
        when(repository.findById(task.getId())).thenReturn(Optional.of(task));

        AgentTask result = service.advance(task.getId(), 100, "generated");

        assertEquals(AgentTask.Status.STOPPED, result.getStatus());
        assertEquals("Token 预算耗尽", result.getStopReason());
    }

    @Test
    void stopsWhenResumingAfterDeadline() {
        AgentTask task = createTask(new AgentTaskPolicy(5, 1_000, Duration.ofSeconds(1)));
        when(repository.findById(task.getId())).thenReturn(Optional.of(task));
        service.pause(task.getId(), "用户暂时离开", "waiting");

        AgentTaskService laterService = serviceAt(NOW.plusSeconds(2));
        AgentTask result = laterService.resume(task.getId());

        assertEquals(AgentTask.Status.STOPPED, result.getStatus());
        assertEquals("恢复时任务已经超时", result.getStopReason());
    }

    @Test
    void supportsHumanHandoffAndResumeFromCheckpoint() {
        AgentTask task = createTask(AgentTaskPolicy.DEFAULT);
        when(repository.findById(task.getId())).thenReturn(Optional.of(task));

        service.requireHuman(task.getId(), "微信账号需要登录", "awaiting-login");
        AgentTask resumed = service.resume(task.getId());

        assertEquals(AgentTask.Status.RUNNING, resumed.getStatus());
        assertEquals("awaiting-login", resumed.getCheckpoint());
        assertNull(resumed.getStopReason());
    }

    @Test
    void completesGoalAndRejectsFurtherSteps() {
        AgentTask task = createTask(AgentTaskPolicy.DEFAULT);
        when(repository.findById(task.getId())).thenReturn(Optional.of(task));

        service.complete(task.getId(), "简报已发送", "delivered");

        assertEquals(AgentTask.Status.COMPLETED, task.getStatus());
        assertThrows(IllegalStateException.class,
                () -> service.advance(task.getId(), 10, "unexpected"));
    }

    @Test
    void discardsCheckpointButRetainsAuditStatus() {
        AgentTask task = createTask(AgentTaskPolicy.DEFAULT);
        when(repository.findById(task.getId())).thenReturn(Optional.of(task));

        AgentTask discarded = service.discard(task.getId(), "用户删除任务");

        assertEquals(AgentTask.Status.DELETED, discarded.getStatus());
        assertNull(discarded.getCheckpoint());
    }

    private AgentTask createTask(AgentTaskPolicy policy) {
        return service.create("smart_briefing", "生成简报", policy, "created");
    }

    private AgentTaskService serviceAt(Instant instant) {
        return new AgentTaskService(repository, traceService,
                Clock.fixed(instant, ZoneOffset.UTC));
    }
}

package com.youkeda.assistant.platform.agent.trace;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AgentTraceServiceTest {

    private static final Instant NOW = Instant.parse("2026-07-28T08:00:00Z");

    @Mock
    private AgentTraceRepository repository;

    private AgentTraceService service;

    @BeforeEach
    void setUp() {
        service = new AgentTraceService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void appendsStructuredDecisionTrace() {
        service.append(
                "task-1",
                2,
                AgentTraceService.EventType.DECISION,
                "网络请求超时",
                "判定为瞬时错误",
                "进行第 2 次重试",
                "等待重试结果");

        ArgumentCaptor<AgentTrace> captor = ArgumentCaptor.forClass(AgentTrace.class);
        verify(repository).save(captor.capture());
        AgentTrace trace = captor.getValue();
        assertEquals("task-1", trace.getTaskId());
        assertEquals(2, trace.getStep());
        assertEquals("判定为瞬时错误", trace.getDecision());
        assertEquals(NOW, trace.getCreatedAt());
    }

    @Test
    void returnsTraceInRepositoryOrder() {
        AgentTrace first = AgentTrace.create(
                "task-1", 0, AgentTraceService.EventType.STARTED,
                "任务已创建", "开始", "初始化", "运行中", NOW);
        AgentTrace second = AgentTrace.create(
                "task-1", 1, AgentTraceService.EventType.STEP,
                "搜索完成", "继续", "生成简报", "成功", NOW.plusSeconds(1));
        when(repository.findByTaskIdOrderByIdAsc("task-1"))
                .thenReturn(List.of(first, second));

        List<AgentTraceService.Entry> entries = service.list("task-1");

        assertEquals(2, entries.size());
        assertEquals(AgentTraceService.EventType.STARTED, entries.get(0).eventType());
        assertEquals("生成简报", entries.get(1).action());
    }

    @Test
    void rejectsInvalidTraceCoordinates() {
        assertThrows(IllegalArgumentException.class,
                () -> service.append(" ", 0, AgentTraceService.EventType.STEP,
                        null, null, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> service.append("task-1", -1, AgentTraceService.EventType.STEP,
                        null, null, null, null));
    }
}

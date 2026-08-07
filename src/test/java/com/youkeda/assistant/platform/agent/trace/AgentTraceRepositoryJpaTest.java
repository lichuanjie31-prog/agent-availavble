package com.youkeda.assistant.platform.agent.trace;

import com.youkeda.assistant.TestJpaConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ContextConfiguration;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@ContextConfiguration(classes = TestJpaConfiguration.class)
class AgentTraceRepositoryJpaTest {

    @Autowired
    private AgentTraceRepository repository;

    @Test
    void persistsAndOrdersTaskTrace() {
        AgentTrace started = AgentTrace.create(
                "task-1", 0, AgentTraceService.EventType.STARTED,
                "任务已创建", "开始", "初始化", "运行中",
                Instant.parse("2026-07-28T08:00:00Z"));
        AgentTrace paused = AgentTrace.create(
                "task-1", 1, AgentTraceService.EventType.PAUSED,
                "用户要求暂停", "保存任务", "写入检查点", "等待恢复",
                Instant.parse("2026-07-28T08:01:00Z"));
        repository.saveAllAndFlush(List.of(started, paused));

        List<AgentTrace> traces = repository.findByTaskIdOrderByIdAsc("task-1");

        assertEquals(2, traces.size());
        assertEquals(AgentTraceService.EventType.STARTED, traces.get(0).getEventType());
        assertEquals(AgentTraceService.EventType.PAUSED, traces.get(1).getEventType());
    }
}

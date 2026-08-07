package com.youkeda.assistant.platform.agent.runtime.task;

import com.youkeda.assistant.TestJpaConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ContextConfiguration;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@ContextConfiguration(classes = TestJpaConfiguration.class)
class AgentTaskRepositoryJpaTest {

    @Autowired
    private AgentTaskRepository repository;

    @Test
    void persistsAndLoadsTaskCheckpoint() {
        AgentTask task = AgentTask.create(
                "smart_briefing",
                "生成 Kimi 简报",
                "account-1:user-1",
                new AgentTaskPolicy(10, 5_000, Duration.ofMinutes(5)),
                "{\"phase\":\"clarify\"}",
                Instant.parse("2026-07-28T08:00:00Z"));

        repository.saveAndFlush(task);
        AgentTask loaded = repository.findById(task.getId()).orElseThrow();

        assertEquals(AgentTask.Status.RUNNING, loaded.getStatus());
        assertEquals("account-1:user-1", loaded.getCorrelationKey());
        AgentTask active = repository
                .findFirstByLoopIdAndCorrelationKeyAndStatusInOrderByUpdatedAtDesc(
                        "smart_briefing",
                        "account-1:user-1",
                        Set.of(AgentTask.Status.RUNNING, AgentTask.Status.PAUSED))
                .orElseThrow();
        assertEquals(task.getId(), active.getId());
        assertEquals("{\"phase\":\"clarify\"}", loaded.getCheckpoint());
    }
}

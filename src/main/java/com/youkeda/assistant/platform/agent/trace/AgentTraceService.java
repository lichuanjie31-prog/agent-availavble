package com.youkeda.assistant.platform.agent.trace;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * 写入和查询结构化 Agent Loop Trace。
 */
@Service
public class AgentTraceService {

    public enum EventType {
        STARTED,
        STEP,
        DECISION,
        PAUSED,
        HUMAN_REQUIRED,
        RESUMED,
        TERMINATED,
        COMPLETED,
        DELETED
    }

    public record Entry(
            Long id,
            String taskId,
            int step,
            EventType eventType,
            String observation,
            String decision,
            String action,
            String outcome,
            Instant createdAt) {
    }

    private final AgentTraceRepository repository;
    private final Clock clock;

    @Autowired
    AgentTraceService(AgentTraceRepository repository) {
        this(repository, Clock.systemUTC());
    }

    AgentTraceService(AgentTraceRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public void append(
            String taskId,
            int step,
            EventType eventType,
            String observation,
            String decision,
            String action,
            String outcome) {
        repository.save(AgentTrace.create(
                requireText(taskId, "taskId 不能为空"),
                requireNonNegative(step, "step 不能为负数"),
                Objects.requireNonNull(eventType, "eventType 不能为空"),
                observation,
                decision,
                action,
                outcome,
                clock.instant()));
    }

    @Transactional(readOnly = true)
    public List<Entry> list(String taskId) {
        return repository.findByTaskIdOrderByIdAsc(requireText(taskId, "taskId 不能为空"))
                .stream()
                .map(AgentTraceService::toEntry)
                .toList();
    }

    private static Entry toEntry(AgentTrace trace) {
        return new Entry(
                trace.getId(),
                trace.getTaskId(),
                trace.getStep(),
                trace.getEventType(),
                trace.getObservation(),
                trace.getDecision(),
                trace.getAction(),
                trace.getOutcome(),
                trace.getCreatedAt());
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }

    private static int requireNonNegative(int value, String message) {
        if (value < 0) {
            throw new IllegalArgumentException(message);
        }
        return value;
    }
}

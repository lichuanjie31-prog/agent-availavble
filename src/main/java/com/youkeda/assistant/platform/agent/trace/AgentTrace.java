package com.youkeda.assistant.platform.agent.trace;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.Getter;

import java.time.Instant;

/**
 * 一条可审计的 Agent Loop 运行记录。
 */
@Entity
@Table(name = "agent_loop_trace", indexes = {
        @Index(name = "idx_agent_loop_trace_task", columnList = "taskId,id")
})
@Getter
class AgentTrace {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 36)
    private String taskId;

    @Column(nullable = false)
    private int step;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AgentTraceService.EventType eventType;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String observation;

    @Column(length = 500)
    private String decision;

    @Column(length = 500)
    private String action;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String outcome;

    @Column(nullable = false)
    private Instant createdAt;

    protected AgentTrace() {
    }

    static AgentTrace create(
            String taskId,
            int step,
            AgentTraceService.EventType eventType,
            String observation,
            String decision,
            String action,
            String outcome,
            Instant createdAt) {
        AgentTrace trace = new AgentTrace();
        trace.taskId = taskId;
        trace.step = step;
        trace.eventType = eventType;
        trace.observation = observation;
        trace.decision = decision;
        trace.action = action;
        trace.outcome = outcome;
        trace.createdAt = createdAt;
        return trace;
    }
}

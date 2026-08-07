package com.youkeda.assistant.platform.agent.runtime.task;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

/**
 * 可暂停和恢复的 Agent Loop 任务检查点。
 */
@Entity
@Table(name = "agent_loop_task", indexes = {
        @Index(name = "idx_agent_loop_task_status_updated", columnList = "status,updatedAt"),
        @Index(name = "idx_agent_loop_task_loop_id", columnList = "loopId"),
        @Index(name = "idx_agent_loop_task_correlation", columnList = "loopId,correlationKey,status")
})
@Getter
public class AgentTask {

    public enum Status {
        RUNNING,
        PAUSED,
        WAITING_HUMAN,
        COMPLETED,
        STOPPED,
        DELETED;

        public boolean isTerminal() {
            return this == COMPLETED || this == STOPPED || this == DELETED;
        }
    }

    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false, length = 80)
    private String loopId;

    @Column(nullable = false, length = 1000)
    private String goal;

    @Column(length = 300)
    private String correlationKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Status status;

    @Column(nullable = false)
    private int currentStep;

    @Column(length = 100)
    private String currentNode;

    @Column(nullable = false)
    private long usedTokens;

    @Column(nullable = false)
    private int maxSteps;

    @Column(nullable = false)
    private long tokenBudget;

    @Column(nullable = false)
    private Instant deadline;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String checkpoint;

    @Column(length = 1000)
    private String stopReason;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected AgentTask() {
    }

    static AgentTask create(
            String loopId,
            String goal,
            String correlationKey,
            AgentTaskPolicy policy,
            String checkpoint,
            Instant now) {
        return create(loopId, goal, correlationKey, policy, null, checkpoint, now);
    }

    static AgentTask create(
            String loopId,
            String goal,
            String correlationKey,
            AgentTaskPolicy policy,
            String currentNode,
            String checkpoint,
            Instant now) {
        AgentTask task = new AgentTask();
        task.id = UUID.randomUUID().toString();
        task.loopId = loopId;
        task.goal = goal;
        task.correlationKey = correlationKey;
        task.status = Status.RUNNING;
        task.maxSteps = policy.maxSteps();
        task.tokenBudget = policy.tokenBudget();
        task.deadline = now.plus(policy.timeout());
        task.currentNode = currentNode;
        task.checkpoint = checkpoint;
        task.createdAt = now;
        task.updatedAt = now;
        return task;
    }

    void advance(long tokenCost, String newCheckpoint, Instant now) {
        advance(tokenCost, currentNode, newCheckpoint, now);
    }

    void advance(
            long tokenCost,
            String newCurrentNode,
            String newCheckpoint,
            Instant now) {
        currentStep++;
        usedTokens += tokenCost;
        currentNode = newCurrentNode;
        checkpoint = newCheckpoint;
        updatedAt = now;
    }

    void changeStatus(Status newStatus, String reason, String newCheckpoint, Instant now) {
        status = newStatus;
        stopReason = reason;
        checkpoint = newCheckpoint;
        updatedAt = now;
    }
}

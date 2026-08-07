package com.youkeda.assistant.platform.agent.runtime.task;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.Optional;

/**
 * Agent 任务检查点仓库。
 */
interface AgentTaskRepository extends JpaRepository<AgentTask, String> {

    Optional<AgentTask> findFirstByLoopIdAndCorrelationKeyAndStatusInOrderByUpdatedAtDesc(
            String loopId,
            String correlationKey,
            Collection<AgentTask.Status> statuses);
}

package com.youkeda.assistant.platform.agent.trace;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Agent Loop 审计记录仓库。
 */
interface AgentTraceRepository extends JpaRepository<AgentTrace, Long> {

    List<AgentTrace> findByTaskIdOrderByIdAsc(String taskId);
}

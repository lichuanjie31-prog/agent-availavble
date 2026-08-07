package com.youkeda.assistant.platform.agent.workflow.contract;

/**
 * 一次 Agent 执行返回给调用方的状态。
 */
public enum AgentLoopStatus {
    COMPLETED,
    PAUSED,
    FAILED
}

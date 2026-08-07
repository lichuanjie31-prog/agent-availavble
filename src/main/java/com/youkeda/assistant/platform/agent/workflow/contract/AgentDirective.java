package com.youkeda.assistant.platform.agent.workflow.contract;

/**
 * 节点完成后交给运行时的控制指令。
 */
public enum AgentDirective {
    CONTINUE,
    WAIT_INPUT,
    WAIT_APPROVAL,
    RETRY_LATER,
    COMPLETE,
    FAIL
}

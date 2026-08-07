package com.youkeda.assistant.platform.agent.runtime.internal;

import com.youkeda.assistant.platform.agent.model.AgentResult;
import com.youkeda.assistant.platform.agent.runtime.AgentState;

/** 单次 Runtime handler 执行结果和可追踪状态。 */
public record RuntimeExecution(
        AgentState state,
        AgentResult result,
        int modelCallCount,
        int toolCallCount,
        String exitReason) {
}

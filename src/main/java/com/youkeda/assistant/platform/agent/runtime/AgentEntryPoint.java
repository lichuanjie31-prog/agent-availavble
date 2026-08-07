package com.youkeda.assistant.platform.agent.runtime;

import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.AgentResult;

/** 渠道调用 Agent 内核的唯一中立入口。 */
public interface AgentEntryPoint {

    AgentResult execute(AgentRequest request);
}

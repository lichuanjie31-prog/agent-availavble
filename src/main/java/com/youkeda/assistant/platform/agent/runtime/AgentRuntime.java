package com.youkeda.assistant.platform.agent.runtime;

import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import com.youkeda.assistant.platform.agent.model.RunContext;

/** 所有渠道进入 Agent 执行系统的唯一 Runtime 契约。 */
public interface AgentRuntime {
    AgentResult run(AgentDefinition agent, AgentRequest request, RunContext context);

    AgentResult resume(String checkpointId, ResumeCommand command, RunContext context);
}

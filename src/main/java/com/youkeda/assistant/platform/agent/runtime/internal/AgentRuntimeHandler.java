package com.youkeda.assistant.platform.agent.runtime.internal;

import com.youkeda.assistant.platform.agent.checkpoint.AgentCheckpoint;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.RunContext;
import com.youkeda.assistant.platform.agent.runtime.AgentDefinition;
import com.youkeda.assistant.platform.agent.runtime.ResumeCommand;

/** Runtime 内部按 agentId 分派的执行适配器。 */
public interface AgentRuntimeHandler {
    String agentId();

    RuntimeExecution run(AgentDefinition definition, AgentRequest request, RunContext context);

    default RuntimeExecution resume(AgentCheckpoint checkpoint,
                                    ResumeCommand command,
                                    RunContext context) {
        AgentRequest previous = checkpoint.request();
        AgentRequest.MessageContent content = command.content() == null
                ? previous.content() : command.content();
        AgentRequest resumed = new AgentRequest(command.commandId(), previous.conversationId(),
                previous.userId(), content, previous.attributes(), context);
        return run(checkpoint.definition(), resumed, context);
    }
}

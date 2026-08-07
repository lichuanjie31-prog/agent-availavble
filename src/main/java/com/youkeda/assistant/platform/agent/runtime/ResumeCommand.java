package com.youkeda.assistant.platform.agent.runtime;

import com.youkeda.assistant.platform.agent.model.AgentRequest;

/** 恢复暂停执行时的身份和用户决定。 */
public record ResumeCommand(
        String commandId,
        String userId,
        String conversationId,
        String runId,
        Decision decision,
        AgentRequest.MessageContent content) {

    public ResumeCommand {
        if (commandId == null || commandId.isBlank()) {
            throw new IllegalArgumentException("commandId must not be blank");
        }
    }

    public enum Decision { SUPPLY_INPUT, APPROVE, REJECT, CANCEL }
}

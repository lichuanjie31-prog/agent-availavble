package com.youkeda.assistant.platform.agent.conversation;

import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.runtime.ResumeCommand;

import java.util.Optional;

/** 在新意图路由前恢复同一用户会话中的待处理执行。 */
public interface ConversationStateManager {
    Optional<ResumeTarget> pendingResume(AgentRequest request);

    record ResumeTarget(String checkpointId, ResumeCommand command) {}
}

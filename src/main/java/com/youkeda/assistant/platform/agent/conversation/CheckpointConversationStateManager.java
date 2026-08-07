package com.youkeda.assistant.platform.agent.conversation;

import com.youkeda.assistant.platform.agent.checkpoint.AgentCheckpoint;
import com.youkeda.assistant.platform.agent.checkpoint.CheckpointStore;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.runtime.PendingAction;
import com.youkeda.assistant.platform.agent.runtime.ResumeCommand;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Optional;

/** 以 CheckpointStore 作为会话暂停状态的唯一数据源。 */
@Component
public final class CheckpointConversationStateManager implements ConversationStateManager {
    private final CheckpointStore checkpoints;

    public CheckpointConversationStateManager(CheckpointStore checkpoints) {
        this.checkpoints = checkpoints;
    }

    @Override
    public Optional<ResumeTarget> pendingResume(AgentRequest request) {
        return checkpoints.findPending(request.userId(), request.conversationId())
                .map(checkpoint -> target(checkpoint, request));
    }

    private ResumeTarget target(AgentCheckpoint checkpoint, AgentRequest request) {
        ResumeCommand command = new ResumeCommand(
                request.requestId(), request.userId(), request.conversationId(),
                checkpoint.request().context().runId(), decision(checkpoint, request.text()),
                request.content());
        return new ResumeTarget(checkpoint.checkpointId(), command);
    }

    private ResumeCommand.Decision decision(AgentCheckpoint checkpoint, String text) {
        if (!(checkpoint.pendingAction() instanceof PendingAction.PendingApproval)) {
            return ResumeCommand.Decision.SUPPLY_INPUT;
        }
        String normalized = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        if (normalized.matches("^(拒绝|取消|不同意|否|no|cancel).*$")) {
            return ResumeCommand.Decision.REJECT;
        }
        return ResumeCommand.Decision.APPROVE;
    }
}

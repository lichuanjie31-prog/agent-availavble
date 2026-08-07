package com.youkeda.assistant.infrastructure.qwen.langgraph.runtime;

import com.youkeda.assistant.infrastructure.qwen.langgraph.LangGraphAgentWorkflow;
import com.youkeda.assistant.platform.agent.runtime.internal.AgentRuntimeHandler;
import com.youkeda.assistant.platform.agent.runtime.internal.AgentDefinitionCatalog;
import com.youkeda.assistant.platform.agent.runtime.internal.RuntimeExecution;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import com.youkeda.assistant.platform.agent.model.RunContext;
import com.youkeda.assistant.platform.agent.runtime.AgentDefinition;
import com.youkeda.assistant.platform.agent.runtime.AgentState;
import com.youkeda.assistant.platform.agent.runtime.PendingAction;
import com.youkeda.assistant.platform.agent.runtime.ResumeCommand;
import com.youkeda.assistant.platform.agent.checkpoint.AgentCheckpoint;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/** 默认聊天的 LangGraph4j Runtime 适配器。 */
@Component
public final class LangGraphChatRuntimeHandler implements AgentRuntimeHandler {
    private final LangGraphAgentWorkflow workflow;

    public LangGraphChatRuntimeHandler(LangGraphAgentWorkflow workflow) {
        this.workflow = workflow;
    }

    @Override
    public String agentId() { return AgentDefinitionCatalog.CHAT_AGENT; }

    @Override
    public RuntimeExecution run(AgentDefinition definition,
                                AgentRequest request,
                                RunContext context) {
        AgentResult result = workflow.execute(request, definition.agentId());
        Map<String, Object> variables = workflow.takePendingSnapshot()
                .<Map<String, Object>>map(snapshot -> Map.of("runtime.pendingSnapshot", snapshot))
                .orElse(Map.of());
        return execution(definition, request, context, result, variables,
                workflow.takeExecutionSummary());
    }

    @Override
    public RuntimeExecution resume(AgentCheckpoint checkpoint,
                                   ResumeCommand command,
                                   RunContext context) {
        Object value = checkpoint.state().variables().get("runtime.pendingSnapshot");
        if (!(value instanceof LangGraphAgentWorkflow.PendingSnapshot snapshot)) {
            return AgentRuntimeHandler.super.resume(checkpoint, command, context);
        }
        AgentRequest previous = checkpoint.request();
        AgentRequest resumed = new AgentRequest(command.commandId(), previous.conversationId(),
                previous.userId(), command.content() == null ? previous.content() : command.content(),
                previous.attributes(), context);
        AgentResult result = workflow.resumeApproved(resumed, snapshot);
        Map<String, Object> variables = workflow.takePendingSnapshot()
                .<Map<String, Object>>map(next -> Map.of("runtime.pendingSnapshot", next))
                .orElse(Map.of());
        return execution(checkpoint.definition(), resumed, context, result, variables,
                workflow.takeExecutionSummary());
    }

    private static RuntimeExecution execution(AgentDefinition definition,
                                              AgentRequest request,
                                              RunContext context,
                                              AgentResult result,
                                              Map<String, Object> variables,
                                              LangGraphAgentWorkflow.ExecutionSummary summary) {
        PendingAction pending = null;
        AgentState.RunStatus status;
        if (result instanceof AgentResult.MissingInformationResult missing) {
            status = AgentState.RunStatus.WAITING_INPUT;
            pending = new PendingAction.MissingInformation(
                    missing.prompt(), missing.missingFields());
        } else if (result instanceof AgentResult.PendingApprovalResult approval) {
            status = AgentState.RunStatus.WAITING_APPROVAL;
            pending = new PendingAction.PendingApproval(approval.prompt(),
                    approval.approvalId(), java.util.Set.of(), approval.details());
        } else if (result instanceof AgentResult.ErrorResult error
                && error.code() == AgentResult.ErrorCode.TIMEOUT) {
            status = AgentState.RunStatus.TIMED_OUT;
        } else if (result instanceof AgentResult.ErrorResult) {
            status = AgentState.RunStatus.FAILED;
        } else {
            status = AgentState.RunStatus.COMPLETED;
        }
        AgentState state = new AgentState(context.runId(), definition.agentId(), request.userId(),
                request.conversationId(), 1, context.runId() + ":1", status,
                request.content(), List.of(), summary.skillId(),
                summary.toolNames().isEmpty() ? definition.defaultTools() : summary.toolNames(), pending,
                variables, result, context.startedAt());
        return new RuntimeExecution(state, result, summary.modelCalls(),
                summary.toolCalls(), status.name());
    }
}

package com.youkeda.assistant.platform.agent.runtime;

import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.AgentResult;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/** Runtime 边界使用的不可变公共状态。 */
public record AgentState(
        String runId,
        String agentId,
        String userId,
        String conversationId,
        int step,
        String stepId,
        RunStatus status,
        AgentRequest.MessageContent input,
        List<ConversationMessage> messages,
        String selectedSkillId,
        Set<String> allowedTools,
        PendingAction pendingAction,
        Map<String, Object> variables,
        AgentResult result,
        Instant startedAt) {

    private static final Pattern VARIABLE_NAME =
            Pattern.compile("[a-z][a-zA-Z0-9]*(?:\\.[a-z][a-zA-Z0-9]*)*");

    public AgentState {
        runId = required(runId, "runId");
        agentId = required(agentId, "agentId");
        userId = required(userId, "userId");
        conversationId = required(conversationId, "conversationId");
        if (step < 0) throw new IllegalArgumentException("step must not be negative");
        stepId = required(stepId, "stepId");
        status = Objects.requireNonNull(status, "status must not be null");
        input = Objects.requireNonNull(input, "input must not be null");
        messages = messages == null ? List.of() : List.copyOf(messages);
        selectedSkillId = selectedSkillId == null ? "" : selectedSkillId;
        allowedTools = allowedTools == null ? Set.of() : Set.copyOf(allowedTools);
        variables = variables == null ? Map.of() : Map.copyOf(variables);
        variables.forEach(AgentState::validateVariable);
        startedAt = Objects.requireNonNull(startedAt, "startedAt must not be null");
    }

    public static AgentState initial(AgentDefinition definition, AgentRequest request) {
        return new AgentState(request.context().runId(), definition.agentId(), request.userId(),
                request.conversationId(), 0, request.context().runId() + ":0",
                RunStatus.RUNNING, request.content(), List.of(), "",
                definition.defaultTools(), null, Map.of(), null,
                request.context().startedAt());
    }

    private static void validateVariable(String name, Object value) {
        if (name == null || !VARIABLE_NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("invalid variable name: " + name);
        }
        String typeName = value.getClass().getName();
        if (typeName.startsWith("org.springframework.")
                || typeName.startsWith("com.github.wechat")) {
            throw new IllegalArgumentException("unsupported variable type: "
                    + value.getClass().getName());
        }
    }

    private static String required(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return value;
    }

    public enum RunStatus {
        RUNNING, WAITING_INPUT, WAITING_APPROVAL, WAITING_EXTERNAL,
        COMPLETED, FAILED, TIMED_OUT, BLOCKED, CANCELLED
    }

    public record ConversationMessage(Role role, String content) {
        public ConversationMessage {
            role = Objects.requireNonNull(role, "role must not be null");
            content = content == null ? "" : content;
        }
        public enum Role { USER, ASSISTANT, TOOL }
    }
}

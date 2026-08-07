package com.youkeda.assistant.infrastructure.qwen.langgraph;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Agent 图状态
 *
 * 包含一次图调用的所有状态信息
 */
public final class AgentState extends org.bsc.langgraph4j.state.AgentState {
    public static final String USER_ID = "userId";
    public static final String MESSAGE_ID = "messageId";
    public static final String TURN_ID = "turnId";
    public static final String CURRENT_QUERY = "currentQuery";
    public static final String MESSAGES = "messages";
    public static final String PENDING_TOOL_CALLS = "pendingToolCalls";
    public static final String ITERATION_COUNT = "iterationCount";
    public static final String FINAL_ANSWER = "finalAnswer";
    public static final String ERROR = "error";
    public static final String LAST_TOOL_NAMES = "lastToolNames";
    public static final String ACTIVE_SKILL_NAMES = "activeSkillNames";
    public static final String ALLOWED_TOOL_NAMES = "allowedToolNames";
    public static final String PENDING_APPROVAL = "pendingApproval";
    public static final String TOOL_FAILURE_COUNT = "toolFailureCount";
    public static final String EXECUTED_TOOL_SIGNATURES = "executedToolSignatures";
    public static final String APPROVED_TOOL_NAMES = "approvedToolNames";
    public static final String AGENT_ID = "agentId";
    public static final String KNOWLEDGE_ACCOUNT_ID = "knowledgeAccountId";
    public static final String WECHAT_FROM_USER_ID = "wechatFromUserId";
    public static final String INTENT = "intent";

    public AgentState(Map<String, Object> initData) {
        super(initData);
    }

    public String userId() {
        return value(USER_ID).map(Object::toString).orElse("");
    }

    public Long messageId() {
        return this.<Long>value(MESSAGE_ID).orElse(null);
    }

    public String turnId() { return value(TURN_ID).map(Object::toString).orElse(""); }

    public String currentQuery() { return value(CURRENT_QUERY).map(Object::toString).orElse(""); }

    public List<Map<String, Object>> messages() {
        return this.<List<Map<String, Object>>>value(MESSAGES).orElse(List.of());
    }

    public List<PendingToolCall> pendingToolCalls() {
        return this.<List<PendingToolCall>>value(PENDING_TOOL_CALLS).orElse(List.of());
    }

    public int iterationCount() {
        return this.<Integer>value(ITERATION_COUNT).orElse(0);
    }

    public Optional<String> finalAnswer() {
        return this.<String>value(FINAL_ANSWER);
    }

    public Optional<String> error() {
        return this.<String>value(ERROR);
    }

    /**
     * 上一轮调用的工具名（用于 Skill 加载）
     */
    @SuppressWarnings("unchecked")
    @Deprecated(forRemoval = true)
    public List<String> lastToolNames() {
        return this.<List<String>>value(LAST_TOOL_NAMES).orElse(List.of());
    }

    public List<String> activeSkillNames() {
        return this.<List<String>>value(ACTIVE_SKILL_NAMES).orElse(List.of());
    }

    public Set<String> allowedToolNames() {
        return this.<Set<String>>value(ALLOWED_TOOL_NAMES).orElse(Set.of());
    }

    public Optional<com.youkeda.assistant.platform.skill.PendingApproval> pendingApproval() {
        return this.<com.youkeda.assistant.platform.skill.PendingApproval>value(PENDING_APPROVAL);
    }

    public int toolFailureCount() {
        return this.<Integer>value(TOOL_FAILURE_COUNT).orElse(0);
    }

    public Set<String> executedToolSignatures() {
        return this.<Set<String>>value(EXECUTED_TOOL_SIGNATURES).orElse(Set.of());
    }

    public Set<String> approvedToolNames() {
        return this.<Set<String>>value(APPROVED_TOOL_NAMES).orElse(Set.of());
    }

    public String agentId() {
        return value(AGENT_ID).map(Object::toString).orElse("chat-agent");
    }

    public String knowledgeAccountId() {
        return value(KNOWLEDGE_ACCOUNT_ID).map(Object::toString).orElse("");
    }

    public String wechatFromUserId() {
        return value(WECHAT_FROM_USER_ID).map(Object::toString).orElse("");
    }

    public String intent() {
        return value(INTENT).map(Object::toString).orElse("");
    }

}

package com.youkeda.assistant.platform.tool.context;

/** 由 Agent 执行链注入的可信上下文，禁止让模型自行提供这些身份字段。 */
public record ToolExecutionContext(
        String userId,
        String turnId,
        String toolCallId,
        String knowledgeAccountId,
        String wechatFromUserId) {

    public ToolExecutionContext(String userId, String turnId, String toolCallId) {
        this(userId, turnId, toolCallId, "", "");
    }

    public ToolExecutionContext(String userId, String turnId, String toolCallId,
                                 String knowledgeAccountId) {
        this(userId, turnId, toolCallId, knowledgeAccountId, "");
    }
}

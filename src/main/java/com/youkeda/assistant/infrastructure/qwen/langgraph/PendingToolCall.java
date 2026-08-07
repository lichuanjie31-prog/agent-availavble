package com.youkeda.assistant.infrastructure.qwen.langgraph;

import java.io.Serializable;

/**
 * 待执行的工具调用
 *
 * 替代原 function.api.ToolCall，由 LlmCallNode 从 LangChain4j 响应中提取。
 * 需要 Serializable：LangGraph4j 在节点间克隆状态时会序列化。
 */
public record PendingToolCall(
        String id,
        String name,
        String arguments
) implements Serializable {}

package com.youkeda.assistant.platform.tool.runtime;

import com.youkeda.assistant.platform.agent.model.RunContext;
import com.youkeda.assistant.platform.tool.ToolExecutionResult;
import com.youkeda.assistant.platform.tool.ToolInvocation;
import com.youkeda.assistant.platform.tool.ToolRegistry;
import com.youkeda.assistant.platform.tool.ToolSelectionContext;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 旧 AgentToolRegistry 的兼容门面，执行统一委托给平台 ToolExecutor。 */
@Component
public final class SpringAgentToolRegistry implements AgentToolRegistry {

    private final ToolRegistry registry;
    private final com.youkeda.assistant.platform.tool.ToolExecutor executor;

    public SpringAgentToolRegistry(
            ToolRegistry registry,
            com.youkeda.assistant.platform.tool.ToolExecutor executor) {
        this.registry = registry;
        this.executor = executor;
    }

    @Override
    public Set<String> names() {
        return registry.all().stream()
                .filter(com.youkeda.assistant.platform.tool.ToolDescriptor::enabled)
                .map(com.youkeda.assistant.platform.tool.ToolDescriptor::name)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public AgentToolResult execute(
            AgentToolCall call,
            ExecutionContext legacyContext) {
        ExecutionContext context = legacyContext == null
                ? new ExecutionContext("", "") : legacyContext;
        Map<String, Object> attributes = new java.util.LinkedHashMap<>();
        if (!context.knowledgeAccountId().isBlank()) {
            attributes.put("knowledgeAccountId", context.knowledgeAccountId());
        }
        if (!context.wechatFromUserId().isBlank()) {
            attributes.put("wechatFromUserId", context.wechatFromUserId());
        }
        RunContext runContext = new RunContext(
                nonBlank(context.turnId(), call.id()),
                nonBlank(context.correlationKey(), "anonymous"),
                Instant.now(), Map.copyOf(attributes));
        ToolSelectionContext selectionContext = new ToolSelectionContext(
                context.agentId(), "", context.skillId(), runContext,
                context.allowedToolNames(), context.approvedToolNames());
        ToolExecutionResult result = executor.execute(
                new ToolInvocation(call.id(), call.name(), call.arguments()),
                selectionContext);
        return result.successful()
                ? AgentToolResult.success(call, result.output())
                : AgentToolResult.failure(call, result.output(), result.retryable());
    }

    private static String nonBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}

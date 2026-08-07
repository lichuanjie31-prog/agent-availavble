package com.youkeda.assistant.platform.agent.runtime;

import com.youkeda.assistant.platform.agent.checkpoint.CheckpointStore;
import com.youkeda.assistant.platform.agent.model.RunContext;
import com.youkeda.assistant.platform.tool.ToolExecutionResult;
import com.youkeda.assistant.platform.tool.ToolExecutor;
import com.youkeda.assistant.platform.tool.ToolInvocation;
import com.youkeda.assistant.platform.tool.ToolSelectionContext;

import java.util.Set;
import java.util.UUID;

/**
 * 领域 Workflow 的统一基础设施服务门面。
 *
 * <p>所有领域 Workflow 需要调用模型或工具时，必须通过此门面，不得直接注入 Tool Bean 或模型 SDK。
 */
public final class RuntimeServices {
    private final ToolExecutor toolExecutor;
    private final StepBudget stepBudget;
    private final RunContext runContext;
    private final String agentId;
    private final String intent;

    public RuntimeServices(ToolExecutor toolExecutor,
                           StepBudget stepBudget,
                           RunContext runContext,
                           String agentId,
                           String intent) {
        this.toolExecutor = toolExecutor;
        this.stepBudget = stepBudget;
        this.runContext = runContext;
        this.agentId = agentId;
        this.intent = intent;
    }

    /** 通过统一平台执行一次工具调用，自动管理步骤预算。 */
    public ToolExecutionResult executeTool(String toolName, String arguments) {
        if (!stepBudget.tryClaimToolCall()) {
            return new ToolExecutionResult(
                    UUID.randomUUID().toString(), toolName,
                    ToolExecutionResult.Status.RATE_LIMITED,
                    "步骤预算已耗尽，工具调用被阻止: " + toolName,
                    false, 0);
        }
        return toolExecutor.execute(
                new ToolInvocation(UUID.randomUUID().toString(), toolName, arguments),
                selectionContext(Set.of(toolName)));
    }

    /** 通过统一平台执行一次工具调用，指定允许的工具名称集合。 */
    public ToolExecutionResult executeTool(String toolName, String arguments, Set<String> allowedTools) {
        if (!stepBudget.tryClaimToolCall()) {
            return new ToolExecutionResult(
                    UUID.randomUUID().toString(), toolName,
                    ToolExecutionResult.Status.RATE_LIMITED,
                    "步骤预算已耗尽，工具调用被阻止: " + toolName,
                    false, 0);
        }
        return toolExecutor.execute(
                new ToolInvocation(UUID.randomUUID().toString(), toolName, arguments),
                selectionContext(allowedTools));
    }

    /** 获取步骤预算，用于 Workflow 自身节点计数。 */
    public StepBudget stepBudget() { return stepBudget; }

    /** 获取运行上下文。 */
    public RunContext runContext() { return runContext; }

    /** Agent ID。 */
    public String agentId() { return agentId; }

    /** Intent 标识。 */
    public String intent() { return intent; }

    private ToolSelectionContext selectionContext(Set<String> requestedTools) {
        return new ToolSelectionContext(
                agentId, intent, "", runContext,
                requestedTools, Set.of());
    }
}

package com.youkeda.assistant.platform.agent.runtime;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * 整个请求唯一的步骤预算，由 UnifiedAgentRuntime 创建并传递给所有子组件。
 *
 * <p>区分 workflow 步骤、模型调用和工具调用的预算，支持按工具名单独限流。
 */
public final class StepBudget {
    private final int maxWorkflowSteps;
    private final int maxModelCalls;
    private final int maxToolCalls;
    private final int maxToolCallsPerName;

    private final AtomicInteger workflowSteps = new AtomicInteger(0);
    private final AtomicInteger modelCalls = new AtomicInteger(0);
    private final AtomicInteger toolCalls = new AtomicInteger(0);

    public StepBudget(int maxWorkflowSteps, int maxModelCalls, int maxToolCalls, int maxToolCallsPerName) {
        this.maxWorkflowSteps = Math.max(1, maxWorkflowSteps);
        this.maxModelCalls = Math.max(1, maxModelCalls);
        this.maxToolCalls = Math.max(1, maxToolCalls);
        this.maxToolCallsPerName = Math.max(1, maxToolCallsPerName);
    }

    public static StepBudget defaults() {
        return new StepBudget(20, 10, 12, 2);
    }

    // -- workflow steps --

    public boolean tryClaimWorkflowStep() {
        return workflowSteps.incrementAndGet() <= maxWorkflowSteps;
    }

    public int workflowStepsUsed() { return workflowSteps.get(); }
    public int maxWorkflowSteps() { return maxWorkflowSteps; }

    // -- model calls --

    public boolean tryClaimModelCall() {
        return modelCalls.incrementAndGet() <= maxModelCalls;
    }

    public int modelCallsUsed() { return modelCalls.get(); }
    public int maxModelCalls() { return maxModelCalls; }

    // -- tool calls --

    public boolean tryClaimToolCall() {
        return toolCalls.incrementAndGet() <= maxToolCalls;
    }

    public int toolCallsUsed() { return toolCalls.get(); }
    public int maxToolCalls() { return maxToolCalls; }
    public int maxToolCallsPerName() { return maxToolCallsPerName; }
}

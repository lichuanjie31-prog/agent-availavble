package com.youkeda.assistant.platform.tool;

/** 执行前再次应用 ToolPolicy，并统一处理失败、超时和追踪。 */
public interface ToolExecutor {

    ToolExecutionResult execute(
            ToolInvocation invocation,
            ToolSelectionContext context);
}

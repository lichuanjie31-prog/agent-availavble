package com.youkeda.assistant.platform.tool.context;

public final class ToolExecutionContextHolder {
    private static final ThreadLocal<ToolExecutionContext> CONTEXT = new ThreadLocal<>();

    private ToolExecutionContextHolder() {
    }

    public static void set(ToolExecutionContext context) {
        CONTEXT.set(context);
    }

    public static ToolExecutionContext require() {
        ToolExecutionContext context = CONTEXT.get();
        if (context == null) {
            throw new IllegalStateException("工具执行上下文不存在");
        }
        return context;
    }

    public static void clear() {
        CONTEXT.remove();
    }
}

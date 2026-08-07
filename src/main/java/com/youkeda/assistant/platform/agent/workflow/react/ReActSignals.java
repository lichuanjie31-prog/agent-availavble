package com.youkeda.assistant.platform.agent.workflow.react;

/**
 * 通用 ReAct 条件边信号。
 */
public final class ReActSignals {

    public static final String OBSERVED = "observed";
    public static final String CALL_TOOLS = "call_tools";
    public static final String CONTINUE_REASONING = "continue_reasoning";
    public static final String ACTED = "acted";

    private ReActSignals() {
    }
}

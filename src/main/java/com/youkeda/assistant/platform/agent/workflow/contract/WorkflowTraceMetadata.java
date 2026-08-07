package com.youkeda.assistant.platform.agent.workflow.contract;

import java.util.LinkedHashMap;
import java.util.Map;

/** 领域 Workflow 向统一 Runtime 回传执行统计的稳定字段。 */
public final class WorkflowTraceMetadata {
    public static final String STEPS = "runtimeSteps";
    public static final String MODEL_CALLS = "runtimeModelCalls";
    public static final String TOOL_CALLS = "runtimeToolCalls";
    public static final String TOOLS = "runtimeTools";

    private WorkflowTraceMetadata() {}

    public static Map<String, Object> of(
            int steps, int modelCalls, int toolCalls, String tools) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put(STEPS, Math.max(0, steps));
        values.put(MODEL_CALLS, Math.max(0, modelCalls));
        values.put(TOOL_CALLS, Math.max(0, toolCalls));
        values.put(TOOLS, tools == null ? "" : tools);
        return Map.copyOf(values);
    }
}

package com.youkeda.assistant.platform.tool;

/** 对 Tool 的暴露与执行使用同一套授权决策。 */
public interface ToolPolicy {

    ToolDecision evaluate(ToolDescriptor tool, ToolSelectionContext context);
}

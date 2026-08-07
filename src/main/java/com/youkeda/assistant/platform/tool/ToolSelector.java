package com.youkeda.assistant.platform.tool;

import java.util.List;

/** 根据 Agent、Skill 和运行状态选择本轮候选 Tool。 */
public interface ToolSelector {

    List<ToolDescriptor> select(ToolSelectionContext context);
}

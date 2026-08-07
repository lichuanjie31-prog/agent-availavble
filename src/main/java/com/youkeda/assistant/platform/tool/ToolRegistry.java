package com.youkeda.assistant.platform.tool;

import java.util.Collection;
import java.util.Optional;

/** 系统全部 Tool 及其元数据的只读注册表。 */
public interface ToolRegistry {

    Collection<ToolDescriptor> all();

    Optional<ToolDescriptor> find(String name);
}

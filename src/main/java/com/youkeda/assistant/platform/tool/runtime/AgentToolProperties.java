package com.youkeda.assistant.platform.tool.runtime;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 普通聊天可使用的工具配置。
 */
@Component
@ConfigurationProperties(prefix = "agent.tools")
public class AgentToolProperties {

    private List<String> defaultAllowlist = new ArrayList<>();
    private long executionTimeoutMs = 15_000;
    /** 工具级别超时覆盖（key=工具名，value=毫秒），优先级高于 executionTimeoutMs。 */
    private Map<String, Long> toolTimeoutOverrides = new HashMap<>();
    private Map<String, Long> executionTimeoutOverridesMs = new LinkedHashMap<>();

    public List<String> getDefaultAllowlist() {
        return List.copyOf(defaultAllowlist);
    }

    public void setDefaultAllowlist(List<String> defaultAllowlist) {
        this.defaultAllowlist = defaultAllowlist == null
                ? new ArrayList<>() : defaultAllowlist.stream()
                .filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
    }

    public long getExecutionTimeoutMs() {
        return executionTimeoutMs;
    }

    public void setExecutionTimeoutMs(long executionTimeoutMs) {
        this.executionTimeoutMs = executionTimeoutMs > 0
                ? executionTimeoutMs : 15_000;
    }

    public Map<String, Long> getToolTimeoutOverrides() {
        return toolTimeoutOverrides == null ? Map.of() : Map.copyOf(toolTimeoutOverrides);
    }

    public void setToolTimeoutOverrides(Map<String, Long> toolTimeoutOverrides) {
        this.toolTimeoutOverrides = toolTimeoutOverrides == null
                ? new HashMap<>() : new HashMap<>(toolTimeoutOverrides);
    }

    public Map<String, Long> getExecutionTimeoutOverridesMs() {
        return Map.copyOf(executionTimeoutOverridesMs);
    }

    public void setExecutionTimeoutOverridesMs(Map<String, Long> overrides) {
        executionTimeoutOverridesMs = new LinkedHashMap<>();
        if (overrides == null) return;
        overrides.forEach((name, timeout) -> {
            if (name != null && !name.isBlank() && timeout != null && timeout > 0) {
                executionTimeoutOverridesMs.put(name, timeout);
            }
        });
    }

    public long executionTimeoutMs(String toolName) {
        Long override = toolName == null ? null : toolTimeoutOverrides.get(toolName);
        if (override != null && override > 0) return override;
        return executionTimeoutOverridesMs.getOrDefault(toolName, executionTimeoutMs);
    }
}

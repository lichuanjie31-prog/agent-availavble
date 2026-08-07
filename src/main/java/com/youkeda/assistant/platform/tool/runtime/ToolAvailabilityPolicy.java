package com.youkeda.assistant.platform.tool.runtime;

import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 统一控制普通聊天可见和可执行的工具。
 *
 * <p>默认启用 Agent 白名单中的所有工具，可通过 {@code agent.tools.default-allowlist} 配置收窄。
 */
@Component
public final class ToolAvailabilityPolicy {

    private final Set<String> enabledTools;
    private final Set<String> runtimeDisabled = ConcurrentHashMap.newKeySet();

    @Autowired
    public ToolAvailabilityPolicy(AgentToolProperties properties,
                                  AgentToolAllowlistCatalog allowlistCatalog) {
        Set<String> configured = normalize(properties.getDefaultAllowlist());
        enabledTools = configured.isEmpty()
                ? Set.copyOf(allowlistCatalog.allowedTools(AgentToolAllowlistCatalog.CHAT_AGENT))
                : Set.copyOf(configured);
    }

    /** 兼容独立构造该策略的旧测试和非 Spring 调用方。 */
    @Deprecated(forRemoval = false)
    public ToolAvailabilityPolicy(AgentToolProperties properties) {
        Set<String> configured = normalize(properties.getDefaultAllowlist());
        enabledTools = configured.isEmpty()
                ? Set.of("calculateExpression", "getCurrentDateTime", "planTransitRoute")
                : Set.copyOf(configured);
    }

    public boolean isEnabled(String toolName) {
        return toolName != null && enabledTools.contains(toolName)
                && !runtimeDisabled.contains(toolName);
    }

    public Set<String> enabledToolNames() {
        return enabledTools.stream().filter(this::isEnabled)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    public void toggle(String toolName, boolean enabled) {
        if (toolName == null || toolName.isBlank()) return;
        if (enabled) runtimeDisabled.remove(toolName);
        else runtimeDisabled.add(toolName);
    }

    private static Set<String> normalize(List<String> values) {
        Set<String> normalized = new LinkedHashSet<>();
        if (values == null) {
            return normalized;
        }
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                normalized.add(value.trim());
            }
        }
        return normalized;
    }
}

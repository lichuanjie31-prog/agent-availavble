package com.youkeda.assistant.platform.tool.provider;

import com.youkeda.assistant.platform.tool.runtime.AgentToolAllowlistCatalog;
import com.youkeda.assistant.platform.tool.runtime.ToolAvailabilityPolicy;
import com.youkeda.assistant.platform.tool.runtime.ToolCatalog;
import com.youkeda.assistant.platform.agent.model.RunContext;
import com.youkeda.assistant.platform.tool.ToolDescriptor;
import com.youkeda.assistant.platform.tool.ToolSelectionContext;
import com.youkeda.assistant.platform.tool.ToolSelector;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.service.tool.DefaultToolExecutor;
import dev.langchain4j.service.tool.ToolExecutor;
import dev.langchain4j.service.tool.ToolProvider;
import dev.langchain4j.service.tool.ToolProviderRequest;
import dev.langchain4j.service.tool.ToolProviderResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** 将 ToolSelector 结果适配为 LangChain4j ToolProviderResult。 */
@Component
public final class SmartToolProvider implements ToolProvider {

    private static final Logger log = LoggerFactory.getLogger(SmartToolProvider.class);

    private final ToolCatalog toolCatalog;
    private final ToolSelector toolSelector;
    private final ToolAvailabilityPolicy availabilityPolicy;

    public SmartToolProvider(
            ToolCatalog toolCatalog,
            ToolSelector toolSelector,
            ToolAvailabilityPolicy availabilityPolicy) {
        this.toolCatalog = toolCatalog;
        this.toolSelector = toolSelector;
        this.availabilityPolicy = availabilityPolicy;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void logEnabledTools() {
        Set<String> enabled = enabledToolNames();
        log.info("ChatAgent default Tool count={}, names={}", enabled.size(), enabled);
    }

    /** 框架回调缺少 Agent 上下文时使用未知 Agent 最小安全集合。 */
    @Override
    public ToolProviderResult provideTools(ToolProviderRequest request) {
        return provideTools(legacyContext(
                AgentToolAllowlistCatalog.UNKNOWN_AGENT, Set.of()));
    }

    /** 保留旧入口，并将其限定为 ChatAgent 与 Skill 请求集合的交集。 */
    public ToolProviderResult provideTools(Set<String> requestedToolNames) {
        return provideTools(legacyContext(
                AgentToolAllowlistCatalog.CHAT_AGENT, requestedToolNames));
    }

    public ToolProviderResult provideTools(ToolSelectionContext context) {
        Map<ToolSpecification, ToolExecutor> tools = new LinkedHashMap<>();
        for (ToolDescriptor descriptor : toolSelector.select(context)) {
            ToolCatalog.ToolBinding binding = toolCatalog.bindings().get(descriptor.name());
            if (binding != null) {
                tools.put(binding.specification(), new DefaultToolExecutor(
                        binding.bean(), binding.method()));
            }
        }
        return new ToolProviderResult(tools);
    }

    public Set<String> enabledToolNames() {
        return toolSelector.select(legacyContext(
                        AgentToolAllowlistCatalog.CHAT_AGENT, Set.of())).stream()
                .map(ToolDescriptor::name)
                .collect(Collectors.toUnmodifiableSet());
    }

    public void toggle(String toolName, boolean enabled) {
        availabilityPolicy.toggle(toolName, enabled);
    }

    private static ToolSelectionContext legacyContext(
            String agentId,
            Set<String> requestedToolNames) {
        String runId = UUID.randomUUID().toString();
        return new ToolSelectionContext(
                agentId, "", requestedToolNames.isEmpty() ? "" : "legacy-skill", new RunContext(
                runId, runId, Instant.now(), Map.of()),
                requestedToolNames, Set.of());
    }
}

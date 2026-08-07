package com.youkeda.assistant.platform.tool.runtime;

import com.youkeda.assistant.platform.tool.ToolDecision;
import com.youkeda.assistant.platform.tool.ToolDescriptor;
import com.youkeda.assistant.platform.tool.ToolPolicy;
import com.youkeda.assistant.platform.tool.ToolRegistry;
import com.youkeda.assistant.platform.tool.ToolSelectionContext;
import com.youkeda.assistant.platform.tool.ToolSelector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/** 基于集中式 Agent 白名单、Skill 范围和 ToolPolicy 选择工具。 */
@Component
public final class  DefaultToolSelector implements ToolSelector {

    private static final Logger log = LoggerFactory.getLogger(DefaultToolSelector.class);

    private final ToolRegistry registry;
    private final ToolPolicy policy;
    private final AgentToolAllowlistCatalog allowlistCatalog;

    public DefaultToolSelector(
            ToolRegistry registry,
            ToolPolicy policy,
            AgentToolAllowlistCatalog allowlistCatalog) {
        this.registry = registry;
        this.policy = policy;
        this.allowlistCatalog = allowlistCatalog;
    }

    @Override
    public List<ToolDescriptor> select(ToolSelectionContext context) {
        long startedAt = System.nanoTime();
        Set<String> candidates = allowlistCatalog.allowedTools(context.agentId());
        List<ToolDescriptor> selected = new ArrayList<>();
        List<String> rejected = new ArrayList<>();
        for (String name : candidates) {
            var descriptor = registry.find(name);
            if (descriptor.isEmpty()) {
                rejected.add(name + ":not-registered");
                continue;
            }
            ToolDecision decision = policy.evaluate(descriptor.get(), context);
            if (decision.allowed()) {
                selected.add(descriptor.get());
            } else {
                rejected.add(name + ":" + decision.status());
            }
        }
        selected.sort(Comparator.comparing(ToolDescriptor::name));
        long durationMillis = (System.nanoTime() - startedAt) / 1_000_000;
        log.info("Tool selection: runId={}, agentId={}, skillId={}, candidateToolCount={}, "
                        + "selectedToolNames={}, rejectedToolNames={}, selectionDurationMs={}",
                context.runContext().runId(), context.agentId(), context.skillId(),
                candidates.size(), selected.stream().map(ToolDescriptor::name).toList(),
                rejected, durationMillis);
        return List.copyOf(selected);
    }
}

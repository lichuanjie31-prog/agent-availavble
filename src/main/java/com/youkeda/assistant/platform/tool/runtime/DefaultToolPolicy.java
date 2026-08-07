package com.youkeda.assistant.platform.tool.runtime;

import com.youkeda.assistant.platform.tool.ToolDecision;
import com.youkeda.assistant.platform.tool.ToolDescriptor;
import com.youkeda.assistant.platform.tool.ToolPolicy;
import com.youkeda.assistant.platform.tool.ToolSelectionContext;
import org.springframework.stereotype.Component;

import java.util.Collection;

/** 统一用于 Tool 暴露阶段和执行阶段的授权策略。 */
@Component
public final class DefaultToolPolicy implements ToolPolicy {

    private static final String DENIED_TOOLS_ATTRIBUTE = "deniedToolNames";

    private final AgentToolAllowlistCatalog allowlistCatalog;

    public DefaultToolPolicy(AgentToolAllowlistCatalog allowlistCatalog) {
        this.allowlistCatalog = allowlistCatalog;
    }

    private static final String NO_SKILL = "NoSkill";

    @Override
    public ToolDecision evaluate(
            ToolDescriptor tool,
            ToolSelectionContext context) {
        if (!tool.enabled()) {
            return ToolDecision.reject("tool disabled");
        }
        if (tool.sensitive() && !context.isApproved(tool.name())) {
            return ToolDecision.requireApproval("explicit approval required");
        }
        if (!allowlistCatalog.allowedTools(context.agentId()).contains(tool.name())) {
            return ToolDecision.reject("tool not allowed for agent");
        }
        // NoSkill 表示没有技能上下文，回退到 allowlist 放行，避免 needMoreInfo 后工具被拒导致循环
        String skillId = context.skillId();
        boolean skillBound = skillId != null && !skillId.isBlank() && !NO_SKILL.equals(skillId);
        if (context.requestedToolNames().isEmpty()) {
            if (skillBound) {
                return ToolDecision.reject("current skill opens no tools");
            }
        } else if (!context.requestedToolNames().contains(tool.name())) {
            return ToolDecision.reject("tool not requested by current skill or state");
        }
        if (isDeniedByRunContext(tool.name(), context)) {
            return ToolDecision.reject("tool denied by run context");
        }
        return ToolDecision.allow();
    }

    private static boolean isDeniedByRunContext(
            String toolName,
            ToolSelectionContext context) {
        Object denied = context.runContext().attributes().get(DENIED_TOOLS_ATTRIBUTE);
        if (denied instanceof Collection<?> collection) {
            return collection.stream().map(String::valueOf).anyMatch(toolName::equals);
        }
        return denied instanceof String value
                && java.util.Arrays.stream(value.split(","))
                .map(String::trim).anyMatch(toolName::equals);
    }
}

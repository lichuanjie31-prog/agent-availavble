package com.youkeda.assistant.platform.skill;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Skill 接口 — 操作手册
 *
 * <p>Skill 是"操作手册"，不执行操作。它只提供：
 * <ul>
 *   <li>工具声明（getBoundTools）— 这个 Skill 关联哪些工具</li>
 *   <li>响应规则（getPromptSegment）— 拼接到 system prompt 的领域知识</li>
 * </ul>
 *
 * <p>执行由 AgentLoop 负责：信息补全 → Graph 执行 → 降级处理。
 */
public interface Skill {

    default String id() { return getName(); }

    /**
     * Skill 名称
     */
    String getName();

    /**
     * Skill 描述
     */
    String getDescription();

    /**
     * 绑定的工具名列表
     */
    List<String> getBoundTools();

    /**
     * 规则片段，拼接到 system prompt 中
     */
    String getPromptSegment();

    default String instructions() { return getPromptSegment(); }

    default Set<String> allowedTools() { return Set.copyOf(getBoundTools()); }

    /** 需要用户确认后才可执行的工具名，默认与 allowedTools 一致。 */
    default Set<String> sensitiveToolNames() { return allowedTools(); }

    default Optional<String> outputSchema() { return Optional.empty(); }

    default SkillPolicy policy() {
        return new SkillPolicy(false, false, getPriority());
    }

    default Set<String> supportedAgentIds() {
        return Set.of("chat-agent");
    }

    default List<String> getTriggerKeywords() {
        return List.of();
    }

    default boolean supports(String input) {
        if (input == null || input.isBlank()) {
            return false;
        }
        String normalized = input.toLowerCase(java.util.Locale.ROOT);
        return getTriggerKeywords().stream()
                .filter(keyword -> keyword != null && !keyword.isBlank())
                .map(keyword -> keyword.toLowerCase(java.util.Locale.ROOT))
                .anyMatch(normalized::contains);
    }

    default boolean supports(SkillContext context) {
        return supportedAgentIds().contains(context.agentId()) && supports(context.userInput());
    }

    /**
     * 优先级（数值越小优先级越高）
     */
    default int getPriority() {
        return 100;
    }

    /**
     * 是否启用
     */
    default boolean isEnabled() {
        return true;
    }
}

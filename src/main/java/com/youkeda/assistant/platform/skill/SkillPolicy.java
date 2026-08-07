package com.youkeda.assistant.platform.skill;

/** Skill 的审批、敏感性与确定性排序策略。 */
public record SkillPolicy(
        boolean requiresConfirmation,
        boolean sensitive,
        int priority) {
}

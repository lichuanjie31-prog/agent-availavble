package com.youkeda.assistant.platform.skill;

import java.util.Optional;
import java.util.Set;

/** SkillLoader 产生的单轮不可变配置。 */
public record LoadedSkill(
        String skillId,
        String instructions,
        Set<String> allowedTools,
        Optional<String> outputSchema,
        SkillPolicy policy,
        Optional<PendingApproval> pendingApproval,
        boolean noSkill) {

    public LoadedSkill {
        instructions = instructions == null ? "" : instructions;
        allowedTools = allowedTools == null ? Set.of() : Set.copyOf(allowedTools);
        outputSchema = outputSchema == null ? Optional.empty() : outputSchema;
        pendingApproval = pendingApproval == null ? Optional.empty() : pendingApproval;
    }
}

package com.youkeda.assistant.platform.skill;

import java.util.Optional;

/** 确定性的 Skill 选择结果，空值明确表示 NoSkill。 */
public record SkillMatch(Optional<Skill> skill, String reason, int candidateCount) {
    public static SkillMatch noSkill(int candidateCount) {
        return new SkillMatch(Optional.empty(), "no matching skill", candidateCount);
    }
}

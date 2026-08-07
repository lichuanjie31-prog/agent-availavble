package com.youkeda.assistant.platform.skill;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 一次用户输入的确定性 Skill 选择结果。 */
public record SkillSelection(
        List<String> skillNames,
        Set<String> allowedToolNames,
        String promptSegment) {

    public SkillSelection {
        skillNames = skillNames == null ? List.of() : List.copyOf(skillNames);
        allowedToolNames = allowedToolNames == null
                ? Set.of() : Set.copyOf(new LinkedHashSet<>(allowedToolNames));
        promptSegment = promptSegment == null ? "" : promptSegment;
    }
}

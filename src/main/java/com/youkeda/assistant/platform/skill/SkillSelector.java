package com.youkeda.assistant.platform.skill;

public interface SkillSelector {
    SkillMatch select(SkillContext context);
}

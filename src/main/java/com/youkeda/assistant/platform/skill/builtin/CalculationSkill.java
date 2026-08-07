package com.youkeda.assistant.platform.skill.builtin;

import com.youkeda.assistant.platform.skill.MdResourceLoader;
import com.youkeda.assistant.platform.skill.Skill;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class CalculationSkill implements Skill {

    private final String promptSegment;

    public CalculationSkill(MdResourceLoader mdResourceLoader) {
        promptSegment = mdResourceLoader.load(getName());
    }

    @Override public String getName() { return "calculation"; }
    @Override public String getDescription() { return "数学计算与单位换算规则"; }
    @Override public List<String> getBoundTools() { return List.of("calculateExpression"); }
    @Override public List<String> getTriggerKeywords() {
        return List.of("计算", "算一下", "百分比", "单位换算", "等于多少");
    }
    @Override public int getPriority() { return 20; }
    @Override public String getPromptSegment() { return promptSegment; }
}

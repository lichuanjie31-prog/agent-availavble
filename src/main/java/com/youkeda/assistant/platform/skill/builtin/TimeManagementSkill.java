package com.youkeda.assistant.platform.skill.builtin;

import com.youkeda.assistant.platform.skill.MdResourceLoader;
import com.youkeda.assistant.platform.skill.Skill;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class TimeManagementSkill implements Skill {

    private final String promptSegment;

    public TimeManagementSkill(MdResourceLoader mdResourceLoader) {
        promptSegment = mdResourceLoader.load(getName());
    }

    @Override public String getName() { return "time-management"; }
    @Override public String getDescription() { return "当前时间查询与时间表达规则"; }
    @Override public List<String> getBoundTools() { return List.of("getCurrentDateTime"); }
    @Override public List<String> getTriggerKeywords() {
        return List.of("几点", "现在时间", "今天几号", "当前日期", "日期是");
    }
    @Override public int getPriority() { return 30; }
    @Override public String getPromptSegment() { return promptSegment; }
}

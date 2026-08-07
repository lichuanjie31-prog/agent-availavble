package com.youkeda.assistant.platform.skill.builtin;

import com.youkeda.assistant.platform.skill.MdResourceLoader;
import com.youkeda.assistant.platform.skill.Skill;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class MemorySkill implements Skill {

    private final String promptSegment;

    public MemorySkill(MdResourceLoader mdResourceLoader) {
        promptSegment = mdResourceLoader.load(getName());
    }

    @Override public String getName() { return "memory"; }
    @Override public String getDescription() { return "长期记忆保存、查询与删除规则"; }
    @Override public List<String> getBoundTools() {
        return List.of("saveMemory", "searchMemory", "deleteMemory");
    }
    @Override public List<String> getTriggerKeywords() {
        return List.of("记住", "记一下", "我的偏好", "我之前", "忘记", "删除记忆");
    }
    @Override public int getPriority() { return 70; }
    @Override public String getPromptSegment() { return promptSegment; }
}

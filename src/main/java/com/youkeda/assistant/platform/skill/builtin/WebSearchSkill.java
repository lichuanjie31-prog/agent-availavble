package com.youkeda.assistant.platform.skill.builtin;

import com.youkeda.assistant.platform.skill.MdResourceLoader;
import com.youkeda.assistant.platform.skill.Skill;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class WebSearchSkill implements Skill {

    private final String promptSegment;

    public WebSearchSkill(MdResourceLoader mdResourceLoader) {
        promptSegment = mdResourceLoader.load(getName());
    }

    @Override public String getName() { return "web-search"; }
    @Override public String getDescription() { return "互联网检索的来源与降级规则"; }
    @Override public List<String> getBoundTools() { return List.of("searchWeb"); }
    @Override public List<String> getTriggerKeywords() {
        return List.of("搜索", "查一下", "最新", "新闻", "实时", "帮我查");
    }
    @Override public int getPriority() { return 70; }
    @Override public String getPromptSegment() { return promptSegment; }
}

package com.youkeda.assistant.platform.skill.builtin;

import com.youkeda.assistant.platform.skill.MdResourceLoader;
import com.youkeda.assistant.platform.skill.Skill;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * 智能简报 Skill — 操作手册
 *
 * <p>只提供响应规则和工具声明，不执行任何操作。
 * 执行由对 应的 AgentLoop（SmartBriefingAgentLoop）负责。
 */
@Component
public class SmartBriefingSkill implements Skill {

    private final String promptSegment;

    public SmartBriefingSkill(MdResourceLoader mdLoader) {
        this.promptSegment = mdLoader.load(getName());
    }

    @Override
    public String getName() {
        return "smart-briefing";
    }

    @Override
    public String getDescription() {
        return "智能简报：新闻搜索、热点汇总、天气信息";
    }

    @Override
    public List<String> getBoundTools() {
        return List.of("searchWeb", "searchNews", "getWeather");
    }

    @Override
    public List<String> getTriggerKeywords() {
        return List.of("简报", "摘要", "新闻汇总");
    }

    @Override
    public Set<String> supportedAgentIds() {
        return Set.of("briefing-agent");
    }

    @Override
    public String getPromptSegment() {
        return promptSegment;
    }

    @Override
    public int getPriority() {
        return 50;
    }
}

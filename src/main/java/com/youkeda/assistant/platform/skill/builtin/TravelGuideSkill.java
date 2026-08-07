package com.youkeda.assistant.platform.skill.builtin;

import com.youkeda.assistant.platform.skill.Skill;
import com.youkeda.assistant.platform.tool.runtime.AgentToolAllowlistCatalog;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/** 旅行 Agent 的规划方法和工具边界。 */
@Component
public final class TravelGuideSkill implements Skill {
    @Override public String getName() { return "travel-guide"; }
    @Override public String getDescription() { return "旅行规划、景点、门票和交通建议"; }
    @Override public List<String> getBoundTools() {
        return List.of("searchWeb", "getWeather", "planTransitRoute");
    }
    @Override public List<String> getTriggerKeywords() { return List.of("旅行", "旅游", "行程"); }
    @Override public Set<String> supportedAgentIds() {
        return Set.of(AgentToolAllowlistCatalog.TRAVEL_AGENT);
    }
    @Override public int getPriority() { return 10; }
    @Override public String getPromptSegment() {
        return "围绕目的地、日期、预算与交通约束执行旅行领域工作流。";
    }
}

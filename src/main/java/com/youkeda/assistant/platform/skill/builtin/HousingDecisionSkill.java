package com.youkeda.assistant.platform.skill.builtin;

import com.youkeda.assistant.platform.skill.Skill;
import com.youkeda.assistant.platform.tool.runtime.AgentToolAllowlistCatalog;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/** 住房 Agent 的决策方法和工具边界。 */
@Component
public final class HousingDecisionSkill implements Skill {
    @Override public String getName() { return "housing-decision"; }
    @Override public String getDescription() { return "租房与买房的候选方案评估"; }
    @Override public List<String> getBoundTools() {
        return List.of("scoreHousingCandidates", "planTransitRoute", "getWeather", "searchAround");
    }
    @Override public List<String> getTriggerKeywords() { return List.of("租房", "买房", "住房"); }
    @Override public Set<String> supportedAgentIds() {
        return Set.of(AgentToolAllowlistCatalog.HOUSING_AGENT);
    }
    @Override public int getPriority() { return 10; }
    @Override public String getPromptSegment() {
        return "围绕预算、区域、通勤与候选房源执行住房领域工作流。";
    }
}

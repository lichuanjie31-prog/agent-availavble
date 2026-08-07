package com.youkeda.assistant.platform.skill.builtin;

import com.youkeda.assistant.platform.skill.Skill;
import com.youkeda.assistant.platform.tool.runtime.AgentToolAllowlistCatalog;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/** 学习计划 Agent 的操作手册。 */
@Component
public final class StudyCoachSkill implements Skill {

    @Override
    public String getName() {
        return "study-coach";
    }

    @Override
    public String getDescription() {
        return "制定、查询、调整学习计划并记录学习进度";
    }

    @Override
    public List<String> getBoundTools() {
        return List.of("studyCoach", "searchKnowledge");
    }

    @Override
    public List<String> getTriggerKeywords() {
        return List.of("学习计划", "每日督学", "学习任务", "学习提醒", "督学", "复习计划");
    }

    @Override
    public Set<String> supportedAgentIds() {
        return Set.of(AgentToolAllowlistCatalog.LEARNING_AGENT);
    }

    @Override
    public int getPriority() {
        return 10;
    }

    @Override
    public String getPromptSegment() {
        return "处理学习计划、学习任务或进度汇报时调用 studyCoach，并完整传递用户原话。"
                + "用户询问已上传课程资料时调用 searchKnowledge。";
    }
}

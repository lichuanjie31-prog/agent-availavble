package com.youkeda.assistant.platform.skill.builtin;

import com.youkeda.assistant.platform.skill.Skill;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

/** 根据简历搜索并筛选猎聘岗位的最小操作手册。 */
@Component
@ConditionalOnProperty(name = "agent.recruitment.liepin.enabled", havingValue = "true")
public final class CareerJobMatchingSkill implements Skill {

    @Override
    public String getName() {
        return "career-job-matching";
    }

    @Override
    public String getDescription() {
        return "根据 PDF 或文字简历匹配猎聘公开岗位";
    }

    @Override
    public List<String> getBoundTools() {
        return List.of("searchLiepinJobs", "readLiepinJob");
    }

    @Override
    public List<String> getTriggerKeywords() {
        return List.of("简历", "求职", "岗位", "工作经历", "项目经历", "技术栈", "工作机会");
    }

    @Override
    public int getPriority() {
        return 20;
    }

    @Override
    public String getPromptSegment() {
        return "用户发送简历或要求找工作时：先从简历提取目标岗位、工作年限和核心技能；"
                + "必须调用一次 searchLiepinJobs 获取真实岗位，城市不明确可按全国搜索，不要反复追问；"
                + "一次搜索成功后直接整理结果，不要重复搜索同一关键词。"
                + "只能根据 searchLiepinJobs 返回的 jobs 字段推荐，严格按用户要求的数量展示；"
                + "每个岗位必须原样给出职位名称、摘要中的公司/薪资/地点、匹配理由、主要差距和 url 中的真实猎聘链接。"
                + "jobs 为空时如实说明未获取到岗位，禁止泛化推荐、编造岗位或编造链接。"
                + "工具调用失败或超时时，只能简要告知本次实时搜索失败并建议稍后重试，禁止用岗位类别或搜索关键词冒充真实职位。"
                + "用户选中岗位后可调用 readLiepinJob 补充详情。绝不能登录、沟通、上传简历或自动投递；"
                + "最终只把猎聘链接交给用户，由用户自行打开并决定是否投递。";
    }
}

package com.youkeda.assistant.platform.skill.builtin;

import com.youkeda.assistant.platform.skill.Skill;
import org.springframework.stereotype.Component;

import java.util.List;

/** 私有知识库检索规则。 */
@Component
public final class KnowledgeSearchSkill implements Skill {

    @Override
    public String getName() {
        return "knowledge-search";
    }

    @Override
    public String getDescription() {
        return "检索当前微信账号已上传的文件和知识库";
    }

    @Override
    public List<String> getBoundTools() {
        return List.of("searchKnowledge");
    }

    @Override
    public List<String> getTriggerKeywords() {
        return List.of("文件", "文档", "知识库", "上传", "原文", "文中", "资料", "材料", "里面");
    }

    @Override
    public int getPriority() {
        return 10;
    }

    @Override
    public String getPromptSegment() {
        return "用户的问题指向已上传文件或知识库时，必须调用 searchKnowledge。"
                + "回答必须引用检索结果中的文件名。检索无结果时应明确告知用户。";
    }
}

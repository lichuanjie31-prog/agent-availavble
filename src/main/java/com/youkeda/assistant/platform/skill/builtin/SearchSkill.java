package com.youkeda.assistant.platform.skill.builtin;

import com.youkeda.assistant.platform.skill.Skill;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 搜索工具 Skill
 *
 * 包含：图片搜索
 */
@Component
public class SearchSkill implements Skill {

    @Override
    public boolean isEnabled() {
        return false;
    }

    @Override
    public String getName() {
        return "search";
    }

    @Override
    public String getDescription() {
        return "搜索工具的响应规则";
    }

    @Override
    public List<String> getBoundTools() {
        return List.of("getImage");
    }

    @Override
    public int getPriority() {
        return 80;
    }

    @Override
    public String getPromptSegment() {
        return """
            ## 搜索工具响应规则

            ### 图片搜索响应格式
            - 确认图片已获取
            - 提示图片将自动发送
            - 简短描述图片类型
            - 使用 emoji：🖼️

            ### 通用规则
            - 图片通过单独通道发送
            - 响应文本保持简洁
            - 不在文本中包含图片URL
            """;
    }
}

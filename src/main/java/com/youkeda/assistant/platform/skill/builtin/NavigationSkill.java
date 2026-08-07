package com.youkeda.assistant.platform.skill.builtin;

import com.youkeda.assistant.platform.skill.Skill;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * 出行导航 Skill
 *
 * 包含：公交路线查询
 */
@Component
public class NavigationSkill implements Skill {

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public String getName() {
        return "navigation";
    }

    @Override
    public String getDescription() {
        return "公交和地铁导航工具的响应规则";
    }

    @Override
    public List<String> getBoundTools() {
        return List.of("planTransitRoute");
    }

    @Override
    public List<String> getTriggerKeywords() {
        return List.of("怎么走", "路线", "地铁", "公交", "导航");
    }

    @Override
    public Set<String> supportedAgentIds() {
        return Set.of("chat-agent", "housing-agent", "travel-agent");
    }

    @Override
    public int getPriority() {
        return 90;
    }

    @Override
    public String getPromptSegment() {
        return """
            ## 出行导航工具响应规则

            ### 公交路线响应格式
            - 显示起点和终点
            - 列出多个方案（带序号）
            - 每个方案包含：
              - 预计时间
              - 步行距离
              - 换乘次数
              - 票价
            - 详细步骤说明
            - 使用 emoji：🚌🚇🚶

            ### 通用规则
            - 优先推荐时间最短的方案
            - 标注地铁/公交线路
            - 说明首末班车时间（如果有）
            - 提醒注意事项

            """;
    }
}

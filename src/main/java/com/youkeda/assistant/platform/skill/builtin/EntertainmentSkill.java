package com.youkeda.assistant.platform.skill.builtin;

import com.youkeda.assistant.platform.skill.Skill;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 娱乐游戏 Skill
 *
 * 包含：运势查询、Steam游戏信息
 */
@Component
public class EntertainmentSkill implements Skill {

    @Override
    public boolean isEnabled() {
        return false;
    }

    @Override
    public String getName() {
        return "entertainment";
    }

    @Override
    public String getDescription() {
        return "娱乐游戏工具的响应规则";
    }

    @Override
    public List<String> getBoundTools() {
        return List.of(
            "getDailyFortune",
            "getGameInfo",
            "getMyLibrary",
            "getRecentlyPlayed",
            "generateHeatmap",
            "generateMyLibraryHeatmap"
        );
    }

    @Override
    public int getPriority() {
        return 50;
    }

    @Override
    public String getPromptSegment() {
        return """
            ## 娱乐游戏工具响应规则

            ### 运势查询响应格式
            - 显示日期（公历/农历）
            - 显示星座/生肖运势
            - 显示黄历宜忌
            - 使用 emoji 增强趣味性：🔮✨
            - 语言风格：轻松活泼

            ### Steam 游戏信息响应格式
            - 显示游戏名称
            - 显示价格（人民币）
            - 显示评价（好评率）
            - 显示当前在线人数
            - 显示游戏类型
            - 使用 emoji：🎮

            ### 游戏库查询响应格式
            - 列出游戏名称（带序号）
            - 显示游戏时长
            - 按时长排序
            - 使用 emoji：🎮🎯

            ### 热点图响应格式
            - 说明已生成图片
            - 提示图片将自动发送
            - 使用 emoji：📊
            """;
    }
}

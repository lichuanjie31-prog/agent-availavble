package com.youkeda.assistant.platform.skill.builtin;

import com.youkeda.assistant.platform.skill.Skill;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 信息查询 Skill
 *
 * 包含：新闻搜索、天气查询、油价查询、汇率查询
 */
@Component
public class InfoQuerySkill implements Skill {

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public String getName() {
        return "info-query";
    }

    @Override
    public String getDescription() {
        return "信息查询工具的响应规则";
    }

    @Override
    public List<String> getBoundTools() {
        return List.of(
            "searchNews",
            "getWeather",
            "getOilPrice",
            "getExchangeRate"
        );
    }

    @Override
    public int getPriority() {
        return 40;
    }

    @Override
    public List<String> getTriggerKeywords() {
        return List.of("天气", "气温", "温度", "下雨", "降雨", "汇率", "油价");
    }

    @Override
    public String getPromptSegment() {
        return """
            ## 信息查询工具响应规则

            ### 新闻搜索响应格式
            - 列出新闻标题（带序号）
            - 显示来源和发布时间
            - 提供简短摘要
            - 附上原文链接
            - 使用 emoji：📰

            ### 天气查询响应格式
            - 显示城市名称
            - 显示天气状况（晴/多云/雨等）
            - 显示温度（当前/最高/最低）
            - 显示体感温度、湿度、风速
            - 使用天气 emoji：☀️🌤️🌧️

            ### 油价查询响应格式
            - 显示省份名称
            - 列出各型号汽油价格
            - 使用表格格式
            - 使用 emoji：⛽

            ### 汇率查询响应格式
            - 显示源货币和目标货币
            - 显示汇率
            - 显示换算结果
            - 使用货币符号：$€¥£
            """;
    }
}

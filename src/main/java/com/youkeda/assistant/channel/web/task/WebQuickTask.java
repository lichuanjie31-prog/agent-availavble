package com.youkeda.assistant.channel.web.task;

import java.util.List;

/**
 * 快捷任务配置。
 *
 * <p>前端展示预设提示词，用户可在发送前编辑。
 * 通用任务直接填充文本，工具任务附带工具提示。
 */
public record WebQuickTask(String id, String title, String prompt, String category) {

    private static final List<WebQuickTask> GENERAL = List.of(
            new WebQuickTask("summarize", "总结", "请帮我总结以下内容：", "通用"),
            new WebQuickTask("rewrite", "改写", "请帮我改写以下内容，使其更清晰流畅：", "通用"),
            new WebQuickTask("translate", "翻译", "请将以下内容翻译为英文：", "通用"),
            new WebQuickTask("analyze-file", "文件分析", "请帮我分析当前会话中上传的文件", "通用")
    );

    private static final List<WebQuickTask> TOOL = List.of(
            new WebQuickTask("weather", "天气查询", "帮我查询今天的天气", "工具"),
            new WebQuickTask("news", "新闻资讯", "帮我看看最近有什么热点新闻", "工具"),
            new WebQuickTask("oil-price", "油价查询", "帮我查询今天的油价", "工具"),
            new WebQuickTask("exchange-rate", "汇率查询", "帮我查询今天的汇率", "工具"),
            new WebQuickTask("reminder", "设置提醒", "帮我设置一个提醒", "工具"),
            new WebQuickTask("route", "路线查询", "帮我查询路线", "工具"),
            new WebQuickTask("math", "数学计算", "帮我计算：", "工具")
    );

    /** 返回全部快捷任务（通用 + 工具）。 */
    public static List<WebQuickTask> all() {
        List<WebQuickTask> combined = new java.util.ArrayList<>(GENERAL.size() + TOOL.size());
        combined.addAll(GENERAL);
        combined.addAll(TOOL);
        return List.copyOf(combined);
    }

    /** 返回首屏高频任务（前 4 个通用任务）。 */
    public static List<WebQuickTask> featured() {
        return GENERAL;
    }
}

package com.youkeda.assistant.feature.chat.tool.fortune;

import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import cn.hutool.core.date.ChineseDate;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatLanguageModel;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 运势查询工具
 * 包含：公历/农历日期、黄历宜忌、星座/生肖运势综合解读
 * 支持查询今日或指定日期运势
 */
@Component
@ToolBean
public final class DailyFortuneTool {

    //设置白名单，过滤无效提问
    private static final Set<String> ZODIACS = Set.of(
            "白羊座", "金牛座", "双子座", "巨蟹座", "狮子座", "处女座",
            "天秤座", "天蝎座", "射手座", "摩羯座", "水瓶座", "双鱼座"
    );

    private static final Set<String> CHINESE_ZODIACS = Set.of(
            "鼠", "牛", "虎", "兔", "龙", "蛇", "马", "羊", "猴", "鸡", "狗", "猪"
    );

    private final ChatLanguageModel chatLanguageModel;

    public DailyFortuneTool(ChatLanguageModel chatLanguageModel) {
        this.chatLanguageModel = chatLanguageModel;
    }

    @Tool("运势查询工具。当用户询问今天/某天运势、黄历、宜忌、星座运势、生肖运势时调用。"
            + "用户可以直接说自己的星座或生肖，也可以只查黄历。")
    public String getDailyFortune(
            @P(value = "用户星座，不传则不输出星座运势",
                    required = false) String zodiac,
            @P(value = "用户生肖，不传则不输出生肖运势",
                    required = false) String chineseZodiac,
            @P(value = "查询日期，格式 yyyy-MM-dd，不传则查询今日",
                    required = false) String date,
            @P(value = "关注重点：all（综合）、almanac（仅黄历）、horoscope（仅运势）。默认 all",
                    required = false) String focus) {

        // 解析查询日期
        LocalDate queryDate;
        try {
            queryDate = (date == null || date.isBlank())
                    ? LocalDate.now()
                    : LocalDate.parse(date.trim());
        } catch (DateTimeParseException e) {
            return "错误：日期格式不正确，请使用 yyyy-MM-dd，例如 2024-12-25";
        }

        ChineseDate lunar = new ChineseDate(queryDate);
        String focusType = (focus == null || focus.isBlank()) ? "all" : focus.toLowerCase().trim();

        // 白名单校验
        String zodiacInput = (zodiac == null) ? null : zodiac.trim();
        String chineseZodiacInput = (chineseZodiac == null) ? null : chineseZodiac.trim();

        if (zodiacInput != null && !zodiacInput.isBlank() && !ZODIACS.contains(zodiacInput)) {
            return "错误：不支持的星座，请使用十二星座中文名，例如：白羊座、金牛座";
        }
        if (chineseZodiacInput != null && !chineseZodiacInput.isBlank() && !CHINESE_ZODIACS.contains(chineseZodiacInput)) {
            return "错误：不支持的生肖，请使用：鼠、牛、虎、兔、龙、蛇、马、羊、猴、鸡、狗、猪";
        }

        // 组装事实信息
        StringBuilder facts = new StringBuilder();
        facts.append("查询日期：").append(queryDate).append("\n");
        facts.append("农历：").append(lunar.getChineseYear())
                .append("年").append(lunar.getChineseMonthName())
                .append(lunar.getChineseDay()).append("\n");
        facts.append("干支：").append(lunar.getCyclical()).append("\n");
        facts.append("生肖：").append(lunar.getChineseZodiac()).append("\n");

        if (zodiacInput != null && !zodiacInput.isBlank()) {
            facts.append("用户星座：").append(zodiacInput).append("\n");
        }
        if (chineseZodiacInput != null && !chineseZodiacInput.isBlank()) {
            facts.append("用户生肖：").append(chineseZodiacInput).append("\n");
        }

        // 调用 LLM 生成运势解读
        List<ChatMessage> messages = new ArrayList<>();
        messages.add(SystemMessage.from(
                "你是一位温和的运势解读助手，熟悉黄历、星座和生肖文化。"
                        + "请根据提供的日期信息生成运势，语气轻松有趣，不要太迷信或绝对。"
                        + "黄历部分请给出宜、忌、幸运色/幸运数字；星座/生肖部分给出简短建议。"));
        messages.add(UserMessage.from(buildPrompt(facts.toString(), focusType)));

        return chatLanguageModel.generate(messages).content().text();
    }

    private String buildPrompt(String facts, String focus) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("请根据以下信息生成运势：\n\n");
        prompt.append(facts).append("\n");

        prompt.append("关注重点：").append(switch (focus) {
            case "almanac" -> "只输出黄历（宜、忌、幸运色/数字），不要星座生肖运势";
            case "horoscope" -> "只输出星座和生肖运势建议，不要黄历宜忌";
            default -> "综合输出黄历、星座运势、生肖运势";
        }).append("\n");

        return prompt.toString();
    }
}

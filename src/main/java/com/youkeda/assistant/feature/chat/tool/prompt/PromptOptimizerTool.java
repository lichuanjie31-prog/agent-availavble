package com.youkeda.assistant.feature.chat.tool.prompt;

import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.output.Response;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Prompt 优化工具
 *
 * 对用户输入进行精简/重构，降低 token 消耗同时提升 AI 理解准确度。
 * 两层优化策略：
 *   1. 规则层：快速去除冗余（填充词、重复、无效开头）
 *   2. AI 层：语义级精炼（调用千问 API 做深度压缩和结构化）
 *
 * 使用方式：LLM 通过 Function Calling 自动调用，mode 参数控制输出格式。
 */
@Component
@ToolBean
public final class PromptOptimizerTool {

    private static final Logger log = LoggerFactory.getLogger(PromptOptimizerTool.class);

    // ============ 可配置的阈值 ============

    /** 超过此长度的文本才触发 AI 层优化（规则精简后计算） */
    private static final int AI_OPTIMIZE_THRESHOLD = 15;

    /** AI 优化 system prompt */
    private static final String AI_SYSTEM_PROMPT = """
            你是一个 prompt 优化专家。将用户输入的文本精简为 AI 能高效理解的指令。
            规则：
            1. 去除所有口语填充词、重复表达、客套话
            2. 将模糊表达转换成精确指令（"看看" → "查询"，"咋样" → "评估"）
            3. 补充必要的隐含上下文（如"明天" → 具体日期）
            4. 保持原意不变，只压缩表达
            5. 直接输出优化后的文本，不要解释不要前缀
            """;

    private final ChatLanguageModel model;

    public PromptOptimizerTool(ChatLanguageModel model) {
        this.model = model;
    }

    // =====================================================
    //  公开 @Tool 方法
    // =====================================================

    /**
     * 优化用户输入
     *
     * @param text 用户输入的原始文本
     * @param mode 输出模式：
     *             "FOR_AI"（默认）- 直接返回精简后的文本，用于继续 AI 处理
     *             "FOR_USER" - 返回优化对照（原句→优化后→说明），供用户确认
     * @return 优化后的文本
     */
    @Tool("优化用户输入使其更简洁清晰。"
        + "当用户输入冗长、口语化严重、包含大量无关信息时调用此工具。"
        + "mode='FOR_AI'返回精简纯文本供继续处理；mode='FOR_USER'返回优化对照供用户确认。")
    public String optimize(
            @P("用户输入的原始文本") String text,
            @P(value = "输出模式：FOR_AI（默认，直接返回精简文本）或 FOR_USER（返回优化对照）",
               required = false) String mode) {

        if (text == null || text.isBlank()) {
            return "";
        }

        String effectiveMode = (mode != null) ? mode : "FOR_AI";
        String original = text;

        // 第1步：规则层快速精简
        String afterRule = ruleBasedTrim(original);
        log.debug("规则精简: [{}] → [{}]", original.length(), afterRule.length());

        // 第2步：判断是否需要 AI 层深度优化
        String finalResult;
        if (needAiOptimize(afterRule)) {
            log.info("触发 AI 层优化, 规则精简后长度={}", afterRule.length());
            finalResult = aiOptimize(afterRule);
        } else {
            finalResult = afterRule;
        }

        // 第3步：根据 mode 格式化输出
        return formatOutput(original, finalResult, effectiveMode);
    }

    // =====================================================
    //  第1步：规则层精简
    // =====================================================

    /**
     * 规则层精简。
     *
     * 用 String.replaceAll() + 正则做快速清理，不调用 AI，零额外 token 成本。
     *
     * 处理顺序：
     * 1. 去填充词 — 去掉"那个、这个、嗯、就是、然后、那个啥"等口语填充
     * 2. 去无意义开头 — 去掉"我想问一下、请问、帮我、能不能"等冗余引导
     * 3. 规范化叠词 — "看看"→"看"、"查查"→"查"等 verb-V 结构
     * 4. 合并空白 — 连续空格/换行归一
     * 5. 去末尾客套 — 去掉"谢谢、感谢、拜托了"等
     */
    String ruleBasedTrim(String text) {
        String result = text;

        // 1. 去填充词：这些词出现在句中任何位置，去掉它们和后面的空白
        result = result.replaceAll("(那个|这个|嗯|就是|然后|那个啥|之类的|什么的)\\s*", "");

        // 2. 去无意义开头：只匹配行首的引导短语
        result = result.replaceAll("^(我想问一下|请问|帮我|能不能|可不可以|麻烦你|我想要|我想)\\s*", "");

        // 3. 规范化叠词：常见动词重叠式保留一个字
        //    比如 看看→看 听听→听 说说→说 想想→想 试试→试 查查→查
        //    用字符组匹配：[看听说读写画走跑试吃玩查] 后面紧跟相同字
        result = result.replaceAll("([看听说读写画走跑试吃玩查])\\1", "$1");

        //    特殊处理三字词：查查看→查
        result = result.replaceAll("查查看", "查");

        // 4. 合并连续空白：多个空格/制表符/换行 → 一个空格
        result = result.replaceAll("\\s+", " ");

        // 5. 去末尾客套话：匹配结尾的感谢/客套短语
        result = result.replaceAll("(谢谢|感谢|拜托了|麻烦了|辛苦了|多谢)\\s*$", "");

        return result.trim();
    }

    // =====================================================
    //  第2步：AI 层决策
    // =====================================================

    /**
     * 判断是否需要 AI 层深度优化。
     *
     * 满足以下任一条件就触发 AI 改写：
     * - 规则精简后仍超过阈值（> 30 字），说明内容依然冗长
     * - 包含模糊表达（"那个啥、什么的、之类的"），需要 AI 补精确
     *
     * 其他情况直接使用规则精简结果，跳 AI 以节省 token。
     */
    boolean needAiOptimize(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }

        // 条件1：规则精简后仍过长 → 交给 AI 做语义级压缩
        if (text.length() > AI_OPTIMIZE_THRESHOLD) {
            log.debug("AI 层触发条件：长度 {} 超过阈值 {}", text.length(), AI_OPTIMIZE_THRESHOLD);
            return true;
        }

        // 条件2：包含模糊表达 → 交给 AI 补精确
        if (text.contains("那个啥") || text.contains("什么的") || text.contains("之类的")) {
            log.debug("AI 层触发条件：包含模糊表达");
            return true;
        }

        return false;
    }

    // =====================================================
    //  第3步：AI 层深度优化
    // =====================================================

    /**
     * 调用千问 API 做深度优化。
     *
     * 流程：
     * 1. 构造 SystemMessage（AI_SYSTEM_PROMPT）+ UserMessage（待优化文本）
     * 2. 调用 model.generate(List<ChatMessage>) 让 AI 精炼
     * 3. 解析 AiMessage.text() 得到优化结果
     * 4. 异常时降级：日志 warn + 返回规则精简后的原文
     *
     * 这里只传两条消息（system + user），不传工具，不传历史，保持专注。
     */
    String aiOptimize(String text) {
        try {
            List<ChatMessage> messages = List.of(
                    SystemMessage.from(AI_SYSTEM_PROMPT),
                    UserMessage.from(text)
            );

            Response<AiMessage> response = model.generate(messages);
            String result = response.content().text();

            if (result != null && !result.isBlank()) {
                log.debug("AI 优化成功: [{}] → [{}]", text.length(), result.length());
                return result;
            }

            // AI 返回空文本，降级
            log.warn("AI 优化返回空文本，降级使用规则精简结果");
            return text;

        } catch (Exception e) {
            log.warn("AI 层优化失败，降级返回规则精简结果", e);
            return text;
        }
    }

    // =====================================================
    //  第4步：按 mode 格式化输出
    // =====================================================

    /**
     * 根据 mode 格式化输出。
     *
     * FOR_AI：    直接返回优化文本。LLM 拿到后继续处理，用户无感。
     * FOR_USER：  返回"优化前→优化后→统计"的对照说明。
     *             用户看到后可以确认 AI 是否理解了正确意图。
     *
     * @param original  原始文本（优化前）
     * @param optimized 优化后文本
     * @param mode      输出模式
     * @return 格式化后的字符串
     */
    String formatOutput(String original, String optimized, String mode) {
        if ("FOR_USER".equalsIgnoreCase(mode)) {
            int saved = original.length() - optimized.length();
            int savedPercent = original.length() > 0
                    ? (saved * 100 / original.length())
                    : 0;

            return "【优化前】" + original
                    + "\n【优化后】" + optimized
                    + "\n---\n"
                    + "精简了 " + Math.abs(saved) + " 个字符，减少约 " + savedPercent + "% 开销";
        }

        // FOR_AI：直接返回优化结果
        return optimized;
    }
}

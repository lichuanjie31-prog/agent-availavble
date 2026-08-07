package com.youkeda.assistant.channel.wechat.processor;

import com.youkeda.assistant.channel.wechat.message.model.InboundMessage;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.regex.Pattern;

/**
 * 根据用户原始消息决定最终使用文字或语音回复。
 *
 * <p>回复形式属于程序控制逻辑，不依赖大模型稳定输出特殊标记。明确的文字要求
 * 拥有最高优先级，其次是明确的语音要求，最后根据消息类型使用默认行为。</p>
 */
@Component
public class VoiceReplyIntentResolver {
    private static final String VOICE_MARKER = "[VOICE]";

    /** 用户明确要求文字回复的常见表达。 */
    private static final List<Pattern> TEXT_PATTERNS = List.of(
            Pattern.compile("(?:请|麻烦|请你|可以|能否|能不能)?\\s*(?:用|以)\\s*(?:文字|文本|打字).{0,8}(?:回复|回答|告诉|说明)"),
            Pattern.compile("(?:不要|别|无需|不用).{0,8}(?:语音|声音)"),
            Pattern.compile("(?:改成|切换成|切换到).{0,8}(?:文字|文本|打字)")
    );

    /** 用户明确要求语音回复的常见表达。 */
    private static final List<Pattern> VOICE_PATTERNS = List.of(
            Pattern.compile("(?:请|麻烦|请你|可以|能否|能不能|帮我)?\\s*(?:用|以)\\s*(?:语音|声音).{0,8}(?:回复|回答|告诉|说)"),
            Pattern.compile("(?:请|麻烦|请你|可以|能否|能不能|帮我)?\\s*(?:用|以)\\s*(?:语音|声音).{0,8}(?:发|发送)"),
            Pattern.compile("^(?:请|麻烦|请你|帮我)\\s*(?:用)?\\s*(?:语音|声音).{0,4}(?:回复|回答|告诉|说)"),
            Pattern.compile("(?:给我|帮我).{0,6}(?:语音|声音).{0,6}(?:回复|回答)"),
            Pattern.compile("(?:请|麻烦|请你)?\\s*(?:发|回复)\\s*(?:一条|一个|个)?\\s*语音"),
            Pattern.compile("(?:把|将).{0,30}(?:读出来|念出来|念给我听)"),
            Pattern.compile("(?:读出来|念出来|念给我听)(?:吧|一下)?[。！!？?]?$"),
            Pattern.compile("^(?:语音回复|发语音)(?:我|一下|吧|[:：,，\\s])")
    );

    /** 回复媒介的最终决策。 */
    public enum ReplyMode {
        TEXT,
        VOICE
    }

    /**
     * 解析回复媒介。
     *
     * @param message 用户原始微信消息
     * @param userText 经过语音识别等预处理后的用户文本
     * @param modelText 模型生成的原始文本，仅用于兼容旧版控制标记
     */
    public ReplyMode resolve(InboundMessage message, String userText, String modelText) {
        String normalizedUserText = normalize(userText);
        if (matchesAny(TEXT_PATTERNS, normalizedUserText)) return ReplyMode.TEXT;
        if (matchesAny(VOICE_PATTERNS, normalizedUserText)) return ReplyMode.VOICE;

        // 兼容历史模型可能返回的标记，迁移完成后无需依赖该分支。
        if (hasVoiceMarker(modelText)) return ReplyMode.VOICE;

        // 语音提问默认语音回复，其他消息默认文字回复。
        return message.getType() == 3 ? ReplyMode.VOICE : ReplyMode.TEXT;
    }

    /** 删除旧版模型输出中的语音控制标记，避免标记显示给用户或进入 TTS。 */
    public String removeVoiceMarker(String text) {
        if (text == null) return null;
        return text.replaceFirst("^\\s*\\[VOICE]\\s*", "").trim();
    }

    /** 判断模型文本是否携带旧版语音控制标记。 */
    private boolean hasVoiceMarker(String text) {
        return text != null && text.stripLeading().startsWith(VOICE_MARKER);
    }

    /** 对用户文本做空值和首尾空白处理。 */
    private String normalize(String text) {
        return text == null ? "" : text.trim();
    }

    /** 判断文本是否命中任意意图表达。 */
    private boolean matchesAny(List<Pattern> patterns, String text) {
        return patterns.stream().anyMatch(pattern -> pattern.matcher(text).find());
    }
}

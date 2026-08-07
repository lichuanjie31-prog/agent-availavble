package com.youkeda.assistant.channel.wechat.processor;

import com.youkeda.assistant.channel.wechat.message.model.InboundMessage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 验证文字、语音和显式回复要求之间的优先级。 */
class VoiceReplyIntentResolverTest {
    private final VoiceReplyIntentResolver resolver = new VoiceReplyIntentResolver();

    @Test
    void textCanExplicitlyRequestVoiceReply() {
        InboundMessage message = message(1, "请用语音回答明天的天气");

        assertEquals(VoiceReplyIntentResolver.ReplyMode.VOICE,
                resolver.resolve(message, message.getText(), "明天晴天"));
    }

    @Test
    void textCanRequestSendingContentAsVoice() {
        InboundMessage message = message(1, "请你用语音给我发一个生日祝福");

        assertEquals(VoiceReplyIntentResolver.ReplyMode.VOICE,
                resolver.resolve(message, message.getText(), "祝你生日快乐"));
    }

    @Test
    void voiceDefaultsToVoiceReply() {
        InboundMessage message = message(3, null);

        assertEquals(VoiceReplyIntentResolver.ReplyMode.VOICE,
                resolver.resolve(message, "[语音消息] 今天天气怎么样", "这是回答"));
    }

    @Test
    void explicitTextRequestOverridesVoiceInputAndLegacyMarker() {
        InboundMessage message = message(3, "请用文字回答");

        assertEquals(VoiceReplyIntentResolver.ReplyMode.TEXT,
                resolver.resolve(message, "[语音消息] 请用文字回答", "[VOICE] 这是回答"));
    }

    @Test
    void normalTextDefaultsToTextReply() {
        InboundMessage message = message(1, "明天的天气怎么样");

        assertEquals(VoiceReplyIntentResolver.ReplyMode.TEXT,
                resolver.resolve(message, message.getText(), "明天晴天"));
    }

    @Test
    void discussingVoiceFeatureDoesNotTriggerVoiceReply() {
        InboundMessage message = message(1, "语音回复功能应该怎么实现");

        assertEquals(VoiceReplyIntentResolver.ReplyMode.TEXT,
                resolver.resolve(message, message.getText(), "可以增加意图识别"));
    }

    @Test
    void removesLegacyVoiceMarker() {
        assertEquals("这是回答", resolver.removeVoiceMarker("  [VOICE] 这是回答"));
    }

    /** 创建测试所需的最小微信消息。 */
    private InboundMessage message(int type, String text) {
        InboundMessage message = new InboundMessage();
        message.setType(type);
        message.setText(text);
        return message;
    }
}

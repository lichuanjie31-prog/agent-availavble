package com.youkeda.assistant.platform.memory.conversation.model;

import lombok.Getter;

@Getter
public class HandlerResult {

    private final String text;
    private final byte[] voiceBytes;
    private final byte[] imageBytes;
    private final boolean isVoice;
    private final boolean isImage;
    private final boolean replyRequired;

    private HandlerResult(String text, byte[] voiceBytes, byte[] imageBytes,
                          boolean isVoice, boolean isImage, boolean replyRequired) {
        this.text = text;
        this.voiceBytes = voiceBytes;
        this.imageBytes = imageBytes;
        this.isVoice = isVoice;
        this.isImage = isImage;
        this.replyRequired = replyRequired;
    }

    /**
     * 文本回复
     */
    public static HandlerResult ofText(String text) {
        return new HandlerResult(text, null, null, false, false, true);
    }

    /**
     * 语音回复
     */
    public static HandlerResult ofVoice(byte[] voiceBytes) {
        return new HandlerResult(null, voiceBytes, null, true, false, true);
    }

    /**
     * 图片回复
     */
    public static HandlerResult ofImage(byte[] imageBytes) {
        return new HandlerResult(null, null, imageBytes, false, true, true);
    }

    /**
     * 处理器已经自行完成消息发送，监听器无需再次回复。
     */
    public static HandlerResult alreadyDelivered() {
        return new HandlerResult(null, null, null, false, false, false);
    }
}

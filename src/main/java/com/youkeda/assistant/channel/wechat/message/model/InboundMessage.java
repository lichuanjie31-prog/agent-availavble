package com.youkeda.assistant.channel.wechat.message.model;

import com.github.wechat.ilink.sdk.core.model.FileItem;
import com.github.wechat.ilink.sdk.core.model.ImageItem;
import com.github.wechat.ilink.sdk.core.model.VoiceItem;
import lombok.Data;

@Data
public class InboundMessage {

    /** 接收该消息的本地微信账号会话 ID。 */
    private String accountId;
    private Long messageId;
    private String fromUserId;
    private String text;
    private int type; // 1=文本, 2=图片, 3=语音, 4=文件
    private String encryptQueryParam;
    private String aesKey;
    private ImageItem imageItem;
    private FileItem fileItem;
    private VoiceItem voiceItem;

    public String getConversationKey() {
        // 兼容非微信入口和升级前测试；生产微信消息总会由绑定 listener 设置 accountId。
        if (accountId == null || accountId.isBlank()) return fromUserId;
        return new WeChatConversationKey(accountId, fromUserId).value();
    }
}

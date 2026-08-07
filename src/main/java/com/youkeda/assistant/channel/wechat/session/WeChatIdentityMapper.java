package com.youkeda.assistant.channel.wechat.session;

import com.youkeda.assistant.channel.wechat.message.model.InboundMessage;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 将微信原始标识单向映射为稳定的内部标识。 */
@Component
public final class WeChatIdentityMapper {
    private final String salt;

    public WeChatIdentityMapper(@Value("${agent.channel.wechat.identity-salt:wechatBot2}") String salt) {
        this.salt = salt;
    }

    public ChannelIdentity map(InboundMessage message) {
        String account = value(message.getAccountId(), "default-account");
        String user = value(message.getFromUserId(), "anonymous");
        return new ChannelIdentity(digest("user|" + user),
                digest("conversation|" + account + "|" + user),
                digest("request|" + account + "|" + message.getMessageId()));
    }

    private String digest(String value) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256")
                    .digest((salt + "|" + value).getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(bytes);
        } catch (Exception error) {
            throw new IllegalStateException("Cannot map channel identity", error);
        }
    }

    private static String value(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}

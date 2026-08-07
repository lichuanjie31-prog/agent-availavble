package com.youkeda.assistant.channel.wechat.account.dto;

import com.youkeda.assistant.channel.wechat.message.model.WeChatAccountStatus;

import java.time.Instant;

public record WeChatSessionResponse(
        String accountId,
        String displayName,
        String botId,
        WeChatAccountStatus status,
        boolean enabled,
        String qrCodeUrl,
        Instant qrCodeExpiresAt,
        Instant lastActiveAt,
        String lastError) {
}

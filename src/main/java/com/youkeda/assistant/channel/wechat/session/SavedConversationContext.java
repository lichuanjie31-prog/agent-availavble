package com.youkeda.assistant.channel.wechat.session;

public record SavedConversationContext(
        String botId,
        String userId,
        String latestContextToken,
        Long sourceMessageId,
        Long sourceMessageTime) {
}

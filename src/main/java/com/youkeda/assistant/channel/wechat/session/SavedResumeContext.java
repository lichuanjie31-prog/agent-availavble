package com.youkeda.assistant.channel.wechat.session;

import java.util.List;

public record SavedResumeContext(
        SavedLoginContext login,
        String updatesCursor,
        List<SavedConversationContext> conversations) {

    public record SavedLoginContext(
            String botToken,
            String userId,
            String botId,
            String baseUrl) {
    }
}

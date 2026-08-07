package com.youkeda.assistant.channel.web;

import java.util.List;

/** Web 聊天请求。 */
public record WebChatRequest(
        String message,
        String conversationId,
        String userId,
        List<String> attachmentIds,
        String clientMessageId) {

    public WebChatRequest {
        attachmentIds = attachmentIds == null ? List.of() : List.copyOf(attachmentIds);
    }

    public WebChatRequest(String message, String conversationId, String userId) {
        this(message, conversationId, userId, List.of(), null);
    }
}

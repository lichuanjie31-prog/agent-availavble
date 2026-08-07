package com.youkeda.assistant.channel.web;

/** Web 聊天响应。 */
public record WebChatResponse(String conversationId, String text, String error) {
    static WebChatResponse text(String conversationId, String text) {
        return new WebChatResponse(conversationId, text, null);
    }
    static WebChatResponse error(String message) { return new WebChatResponse(null, null, message); }
}

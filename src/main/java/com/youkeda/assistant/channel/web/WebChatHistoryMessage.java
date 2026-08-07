package com.youkeda.assistant.channel.web;

import java.time.LocalDateTime;

/** 可安全展示给 Web 用户的历史消息。 */
public record WebChatHistoryMessage(String role, String content, LocalDateTime timestamp) { }

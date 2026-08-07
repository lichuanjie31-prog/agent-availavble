package com.youkeda.assistant.channel.web.message;

import com.youkeda.assistant.platform.memory.conversation.model.ChatMessage;
import java.time.LocalDateTime;
import java.util.Locale;

public record WebMessage(Long id, String role, String content,
                         String status, LocalDateTime createdAt) {

    static WebMessage from(ChatMessage message) {
        String role = message.getRole() == null
                ? "UNKNOWN" : message.getRole().toUpperCase(Locale.ROOT);
        return new WebMessage(message.getId(), role, message.getContent(),
                "COMPLETED", message.getTimestamp());
    }
}

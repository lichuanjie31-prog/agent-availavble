package com.youkeda.assistant.feature.note.domain;

import java.time.LocalDateTime;
import java.util.List;

public record ConversationSlice(List<NoteMessage> messages, LocalDateTime startedAt,
                                LocalDateTime endedAt, long lastMessageId) {
    public boolean isEmpty() {
        return messages == null || messages.isEmpty();
    }
}

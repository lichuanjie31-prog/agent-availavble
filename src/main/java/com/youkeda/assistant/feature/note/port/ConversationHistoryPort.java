package com.youkeda.assistant.feature.note.port;

import com.youkeda.assistant.feature.note.domain.ConversationSlice;

import java.time.LocalDateTime;

public interface ConversationHistoryPort {
    ConversationSlice load(String userId, String excludedTurnId, Long afterMessageId,
                           LocalDateTime initialSince);
}

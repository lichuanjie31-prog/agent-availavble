package com.youkeda.assistant.feature.note.domain;

import java.time.LocalDateTime;
import java.util.List;

public record ConversationNote(String title, String category, List<String> tags,
                               String markdown, LocalDateTime conversationStartedAt,
                               LocalDateTime conversationEndedAt, LocalDateTime savedAt) {
}

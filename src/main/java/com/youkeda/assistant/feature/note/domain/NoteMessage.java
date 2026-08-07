package com.youkeda.assistant.feature.note.domain;

import java.time.LocalDateTime;

public record NoteMessage(long id, String role, String content, LocalDateTime timestamp) {
}

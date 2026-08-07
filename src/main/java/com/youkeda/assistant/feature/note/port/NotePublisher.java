package com.youkeda.assistant.feature.note.port;

import com.youkeda.assistant.feature.note.domain.ConversationNote;

public interface NotePublisher {
    PublishResult publish(String userId, ConversationNote note, String requestedDatabaseUrl);

    record PublishResult(String pageUrl, String databaseUrl) {
    }
}

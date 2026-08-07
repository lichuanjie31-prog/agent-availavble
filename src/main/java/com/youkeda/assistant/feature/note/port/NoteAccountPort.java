package com.youkeda.assistant.feature.note.port;

import java.util.OptionalLong;

public interface NoteAccountPort {
    String createAuthorizationUrl(String userId);
    ConnectionStatus status(String userId);
    void disconnect(String userId);
    OptionalLong lastExportedMessageId(String userId);
    void markExported(String userId, long messageId);

    record ConnectionStatus(boolean connected, String workspaceName, String databaseUrl) {
    }
}

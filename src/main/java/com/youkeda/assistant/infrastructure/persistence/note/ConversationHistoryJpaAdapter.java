package com.youkeda.assistant.infrastructure.persistence.note;

import com.youkeda.assistant.feature.note.domain.ConversationSlice;
import com.youkeda.assistant.feature.note.domain.NoteMessage;
import com.youkeda.assistant.feature.note.port.ConversationHistoryPort;
import com.youkeda.assistant.infrastructure.persistence.repository.ChatMessageRepository;
import com.youkeda.assistant.platform.memory.conversation.model.ChatMessage;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
public final class ConversationHistoryJpaAdapter implements ConversationHistoryPort {
    private final ChatMessageRepository messages;

    public ConversationHistoryJpaAdapter(ChatMessageRepository messages) {
        this.messages = messages;
    }

    @Override
    public ConversationSlice load(String userId, String excludedTurnId, Long afterMessageId,
                                  LocalDateTime initialSince) {
        String turnId = excludedTurnId == null ? "" : excludedTurnId;
        List<ChatMessage> rows = afterMessageId == null
                ? messages.findTop500ByUserIdAndTimestampGreaterThanEqualAndTurnIdNotOrderByIdAsc(
                        userId, initialSince, turnId)
                : messages.findTop500ByUserIdAndIdGreaterThanAndTurnIdNotOrderByIdAsc(
                        userId, afterMessageId, turnId);
        List<NoteMessage> result = rows.stream()
                .filter(row -> row.getContent() != null && !row.getContent().isBlank())
                .filter(row -> "user".equals(row.getRole()) || "assistant".equals(row.getRole()))
                .map(row -> new NoteMessage(row.getId(), row.getRole(), row.getContent(),
                        row.getTimestamp()))
                .toList();
        if (result.isEmpty()) return new ConversationSlice(List.of(), null, null, 0);
        return new ConversationSlice(result, result.getFirst().timestamp(),
                result.getLast().timestamp(), result.getLast().id());
    }
}

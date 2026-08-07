package com.youkeda.assistant.feature.note.application;

import com.youkeda.assistant.feature.note.domain.ConversationNote;
import com.youkeda.assistant.feature.note.domain.ConversationSlice;
import com.youkeda.assistant.feature.note.port.ConversationHistoryPort;
import com.youkeda.assistant.feature.note.port.ConversationNoteSummarizer;
import com.youkeda.assistant.feature.note.port.NoteAccountPort;
import com.youkeda.assistant.feature.note.port.NotePublisher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.OptionalLong;

@Service
public final class ConversationNoteService {
    private final ConversationHistoryPort history;
    private final ConversationNoteSummarizer summarizer;
    private final NoteAccountPort accounts;
    private final NotePublisher publisher;
    private final Clock clock;

    @Autowired
    public ConversationNoteService(ConversationHistoryPort history,
                                   ConversationNoteSummarizer summarizer,
                                   NoteAccountPort accounts,
                                   NotePublisher publisher) {
        this(history, summarizer, accounts, publisher, Clock.systemDefaultZone());
    }

    ConversationNoteService(ConversationHistoryPort history,
                            ConversationNoteSummarizer summarizer,
                            NoteAccountPort accounts,
                            NotePublisher publisher, Clock clock) {
        this.history = history;
        this.summarizer = summarizer;
        this.accounts = accounts;
        this.publisher = publisher;
        this.clock = clock;
    }

    public NoteSaveResult save(String userId, String currentTurnId, String databaseUrl) {
        if (!accounts.status(userId).connected()) {
            throw new IllegalStateException("尚未连接 Notion，请先发送“连接 Notion”");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        OptionalLong cursor = accounts.lastExportedMessageId(userId);
        ConversationSlice slice = history.load(userId, currentTurnId,
                cursor.isPresent() ? cursor.getAsLong() : null,
                now.minus(Duration.ofHours(24)));
        if (slice.isEmpty()) {
            return new NoteSaveResult(false, "没有发现需要保存的新对话", null, 0);
        }
        ConversationNote note = summarizer.summarize(slice, now);
        NotePublisher.PublishResult result = publisher.publish(userId, note, databaseUrl);
        accounts.markExported(userId, slice.lastMessageId());
        return new NoteSaveResult(true, "对话笔记已保存到 Notion", result.pageUrl(),
                slice.messages().size());
    }

    public String connect(String userId) { return accounts.createAuthorizationUrl(userId); }
    public NoteAccountPort.ConnectionStatus status(String userId) { return accounts.status(userId); }
    public void disconnect(String userId) { accounts.disconnect(userId); }
}

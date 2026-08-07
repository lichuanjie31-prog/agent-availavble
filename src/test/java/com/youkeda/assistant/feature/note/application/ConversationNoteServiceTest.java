package com.youkeda.assistant.feature.note.application;

import com.youkeda.assistant.feature.note.domain.ConversationNote;
import com.youkeda.assistant.feature.note.domain.ConversationSlice;
import com.youkeda.assistant.feature.note.domain.NoteMessage;
import com.youkeda.assistant.feature.note.port.ConversationHistoryPort;
import com.youkeda.assistant.feature.note.port.ConversationNoteSummarizer;
import com.youkeda.assistant.feature.note.port.NoteAccountPort;
import com.youkeda.assistant.feature.note.port.NotePublisher;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.*;

class ConversationNoteServiceTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-08-03T04:00:00Z"),
            ZoneId.of("Asia/Shanghai"));

    @Test
    void springSelectsProductionConstructor() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.registerBean(ConversationHistoryPort.class,
                    () -> (user, turn, cursor, since) -> slice());
            context.registerBean(ConversationNoteSummarizer.class,
                    () -> (conversation, now) -> new ConversationNote("标题", "分类",
                            List.of("标签"), "总结", conversation.startedAt(),
                            conversation.endedAt(), now));
            context.registerBean(NoteAccountPort.class, FakeAccounts::new);
            context.registerBean(NotePublisher.class,
                    () -> (user, note, url) -> new NotePublisher.PublishResult("page", "database"));
            context.register(ConversationNoteService.class);
            context.refresh();

            assertNotNull(context.getBean(ConversationNoteService.class));
        }
    }

    @Test
    void firstSaveLoadsRecentDayAndAdvancesCursorAfterPublish() {
        FakeAccounts accounts = new FakeAccounts();
        CapturingHistory history = new CapturingHistory(slice());
        ConversationNoteService service = service(history, accounts,
                (user, note, url) -> new NotePublisher.PublishResult("page", "database"));

        NoteSaveResult result = service.save("u1", "current-turn", null);

        assertTrue(result.saved());
        assertEquals(LocalDateTime.of(2026, 8, 2, 12, 0), history.initialSince);
        assertNull(history.afterMessageId);
        assertEquals(12L, accounts.cursor);
    }

    @Test
    void laterSaveStartsAfterSuccessfulCursor() {
        FakeAccounts accounts = new FakeAccounts();
        accounts.cursor = 9L;
        CapturingHistory history = new CapturingHistory(slice());
        ConversationNoteService service = service(history, accounts,
                (user, note, url) -> new NotePublisher.PublishResult("page", "database"));

        service.save("u1", "current-turn", null);

        assertEquals(9L, history.afterMessageId);
    }

    @Test
    void publishFailureDoesNotAdvanceCursor() {
        FakeAccounts accounts = new FakeAccounts();
        CapturingHistory history = new CapturingHistory(slice());
        ConversationNoteService service = service(history, accounts,
                (user, note, url) -> { throw new IllegalStateException("network"); });

        assertThrows(IllegalStateException.class,
                () -> service.save("u1", "current-turn", null));
        assertNull(accounts.cursor);
    }

    private static ConversationNoteService service(ConversationHistoryPort history,
                                                   FakeAccounts accounts,
                                                   NotePublisher publisher) {
        ConversationNoteSummarizer summarizer = (slice, now) -> new ConversationNote(
                "标题", "分类", List.of("标签"), "总结", slice.startedAt(), slice.endedAt(), now);
        return new ConversationNoteService(history, summarizer, accounts, publisher, CLOCK);
    }

    private static ConversationSlice slice() {
        LocalDateTime time = LocalDateTime.of(2026, 8, 3, 10, 0);
        return new ConversationSlice(List.of(
                new NoteMessage(11, "user", "问题", time),
                new NoteMessage(12, "assistant", "回答", time.plusMinutes(1))),
                time, time.plusMinutes(1), 12);
    }

    private static final class CapturingHistory implements ConversationHistoryPort {
        private final ConversationSlice result;
        private Long afterMessageId;
        private LocalDateTime initialSince;
        private CapturingHistory(ConversationSlice result) { this.result = result; }
        @Override public ConversationSlice load(String userId, String excludedTurnId,
                                                Long afterMessageId,
                                                LocalDateTime initialSince) {
            this.afterMessageId = afterMessageId;
            this.initialSince = initialSince;
            return result;
        }
    }

    private static final class FakeAccounts implements NoteAccountPort {
        private Long cursor;
        @Override public String createAuthorizationUrl(String userId) { return "url"; }
        @Override public ConnectionStatus status(String userId) {
            return new ConnectionStatus(true, "workspace", "database");
        }
        @Override public void disconnect(String userId) { }
        @Override public OptionalLong lastExportedMessageId(String userId) {
            return cursor == null ? OptionalLong.empty() : OptionalLong.of(cursor);
        }
        @Override public void markExported(String userId, long messageId) { cursor = messageId; }
    }
}

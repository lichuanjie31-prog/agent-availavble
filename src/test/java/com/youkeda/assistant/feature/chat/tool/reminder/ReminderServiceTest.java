package com.youkeda.assistant.feature.chat.tool.reminder;

import org.junit.jupiter.api.Test;

import java.time.*;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ReminderServiceTest {
    private static final Instant NOW = Instant.parse("2026-07-23T08:00:00Z");
    private final ReminderRepository repository = mock(ReminderRepository.class);
    private final ReminderService service = new ReminderService(repository,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void createsReminderUsingRequestedZone() {
        when(repository.findByIdempotencyKey("user-1:call-1")).thenReturn(Optional.empty());
        when(repository.saveAndFlush(any())).thenAnswer(invocation -> {
            Reminder reminder = invocation.getArgument(0);
            reminder.setId(7L);
            return reminder;
        });

        Reminder result = service.create("user-1", "", "turn-1", "call-1",
                "交材料", "2026-07-24 15:00:00", "Asia/Shanghai");

        assertEquals(Instant.parse("2026-07-24T07:00:00Z"), result.getTriggerTime());
        assertEquals(ReminderStatus.SCHEDULED, result.getStatus());
        assertEquals("user-1:call-1", result.getIdempotencyKey());
    }

    @Test
    void duplicateToolCallReturnsExistingReminder() {
        Reminder existing = new Reminder();
        existing.setId(9L);
        when(repository.findByIdempotencyKey("user-1:call-1")).thenReturn(Optional.of(existing));

        Reminder result = service.create("user-1", "", "turn-1", "call-1",
                "交材料", "2026-07-24 15:00:00", "Asia/Shanghai");

        assertSame(existing, result);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsPastReminder() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.create("u", "", "t", "c", "内容",
                        "2026-07-23 15:00:00", "Asia/Shanghai"));
        assertEquals("提醒时间必须晚于当前时间", error.getMessage());
    }

    @Test
    void userCannotCancelAnotherUsersReminder() {
        Reminder reminder = new Reminder();
        reminder.setId(1L);
        reminder.setUserId("owner");
        reminder.setStatus(ReminderStatus.SCHEDULED);
        when(repository.findById(1L)).thenReturn(Optional.of(reminder));

        assertFalse(service.cancel("attacker", 1L));
        assertEquals(ReminderStatus.SCHEDULED, reminder.getStatus());
    }

    @Test
    void failedDeliveryIsRetriedThenEventuallyFails() {
        Reminder reminder = new Reminder();
        reminder.setId(1L);
        reminder.setStatus(ReminderStatus.SENDING);
        when(repository.findById(1L)).thenReturn(Optional.of(reminder));

        service.markFailed(1L, new RuntimeException("network"));
        assertEquals(ReminderStatus.SCHEDULED, reminder.getStatus());
        assertEquals(NOW.plus(Duration.ofMinutes(1)), reminder.getNextAttemptAt());

        reminder.setStatus(ReminderStatus.SENDING);
        service.markFailed(1L, new RuntimeException("network"));
        assertEquals(ReminderStatus.SCHEDULED, reminder.getStatus());
        assertEquals(NOW.plus(Duration.ofMinutes(5)), reminder.getNextAttemptAt());

        reminder.setStatus(ReminderStatus.SENDING);
        service.markFailed(1L, new RuntimeException("network"));
        assertEquals(ReminderStatus.FAILED, reminder.getStatus());
        assertNull(reminder.getNextAttemptAt());
    }
}

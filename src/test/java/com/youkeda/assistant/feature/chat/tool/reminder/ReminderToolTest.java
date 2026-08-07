package com.youkeda.assistant.feature.chat.tool.reminder;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.platform.tool.context.ToolExecutionContext;
import com.youkeda.assistant.platform.tool.context.ToolExecutionContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReminderToolTest {
    private final ReminderService service = mock(ReminderService.class);
    private final ReminderTool tool = new ReminderTool(service, new ObjectMapper());

    @AfterEach
    void clearContext() {
        ToolExecutionContextHolder.clear();
    }

    @Test
    void usesTrustedUserContext() {
        ToolExecutionContextHolder.set(new ToolExecutionContext("real-user", "turn-1", "call-1"));
        Reminder reminder = new Reminder();
        reminder.setId(3L);
        reminder.setContent("喝水");
        reminder.setTriggerTime(Instant.parse("2026-07-24T02:00:00Z"));
        reminder.setZoneId("Asia/Shanghai");
        reminder.setStatus(ReminderStatus.SCHEDULED);
        when(service.create("real-user", "", "turn-1", "call-1", "喝水",
                "2026-07-24 10:00:00", "Asia/Shanghai")).thenReturn(reminder);

        String result = tool.createReminder("2026-07-24 10:00:00", "喝水", "Asia/Shanghai");

        assertTrue(result.contains("\"success\":true"));
        assertTrue(result.contains("\"reminderId\":3"));
    }

    @Test
    void usesRawWeChatIdentifiersOnlyForDelivery() {
        ToolExecutionContextHolder.set(new ToolExecutionContext(
                "internal-user", "turn-1", "call-1", "account-1", "wechat-user"));
        Reminder reminder = new Reminder();
        reminder.setId(4L);
        reminder.setContent("喝水");
        reminder.setTriggerTime(Instant.parse("2026-07-24T02:00:00Z"));
        reminder.setZoneId("Asia/Shanghai");
        reminder.setStatus(ReminderStatus.SCHEDULED);
        when(service.create("internal-user", "account-1:wechat-user", "turn-1", "call-1", "喝水",
                "2026-07-24 10:00:00", "Asia/Shanghai")).thenReturn(reminder);

        String result = tool.createReminder("2026-07-24 10:00:00", "喝水", "Asia/Shanghai");

        assertTrue(result.contains("\"success\":true"));
    }

    @Test
    void refusesExecutionWithoutAgentContext() {
        String result = tool.createReminder("2026-07-24 10:00:00", "喝水", null);
        assertTrue(result.contains("\"success\":false"));
    }
}

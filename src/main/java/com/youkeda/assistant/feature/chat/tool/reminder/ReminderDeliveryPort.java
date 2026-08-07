package com.youkeda.assistant.feature.chat.tool.reminder;

/** Delivers a due reminder through the active outbound channel. */
@FunctionalInterface
public interface ReminderDeliveryPort {

    void send(Reminder reminder) throws Exception;
}

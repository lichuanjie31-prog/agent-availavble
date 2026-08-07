package com.youkeda.assistant.feature.chat.tool.reminder;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

@Service
public class ReminderService {
    public static final DateTimeFormatter INPUT_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int MAX_ATTEMPTS = 3;
    private final ReminderRepository repository;
    private final Clock clock;

    @Autowired
    public ReminderService(ReminderRepository repository) {
        this(repository, Clock.systemUTC());
    }

    ReminderService(ReminderRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public Reminder create(String userId, String deliveryKey, String turnId, String toolCallId,
                           String content, String triggerAt, String requestedZone) {
        if (content == null || content.isBlank()) throw new IllegalArgumentException("提醒内容不能为空");
        if (content.length() > 500) throw new IllegalArgumentException("提醒内容不能超过500个字符");
        ZoneId zone;
        try {
            zone = ZoneId.of(requestedZone == null || requestedZone.isBlank()
                    ? "Asia/Shanghai" : requestedZone);
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("无效时区: " + requestedZone);
        }
        Instant trigger;
        try {
            trigger = LocalDateTime.parse(triggerAt, INPUT_FORMAT).atZone(zone).toInstant();
        } catch (DateTimeParseException | NullPointerException e) {
            throw new IllegalArgumentException("提醒时间格式必须为 yyyy-MM-dd HH:mm:ss");
        }
        Instant now = clock.instant();
        if (!trigger.isAfter(now)) throw new IllegalArgumentException("提醒时间必须晚于当前时间");

        String key = userId + ":" + toolCallId;
        Reminder existing = repository.findByIdempotencyKey(key).orElse(null);
        if (existing != null) return existing;

        Reminder reminder = new Reminder();
        reminder.setUserId(userId);
        reminder.setDeliveryKey(deliveryKey);
        reminder.setSourceTurnId(turnId);
        reminder.setIdempotencyKey(key);
        reminder.setContent(content.trim());
        reminder.setTriggerTime(trigger);
        reminder.setZoneId(zone.getId());
        reminder.setStatus(ReminderStatus.SCHEDULED);
        reminder.setAttemptCount(0);
        reminder.setCreatedAt(now);
        reminder.setUpdatedAt(now);
        try {
            return repository.saveAndFlush(reminder);
        } catch (DataIntegrityViolationException e) {
            return repository.findByIdempotencyKey(key).orElseThrow(() -> e);
        }
    }

    public List<Reminder> listActive(String userId) {
        return repository.findByUserIdAndStatusInOrderByTriggerTimeAsc(userId,
                List.of(ReminderStatus.SCHEDULED, ReminderStatus.SENDING));
    }

    @Transactional
    public boolean cancel(String userId, long reminderId) {
        Reminder reminder = repository.findById(reminderId).orElse(null);
        if (reminder == null || !reminder.getUserId().equals(userId)) return false;
        if (reminder.getStatus() != ReminderStatus.SCHEDULED) return false;
        reminder.setStatus(ReminderStatus.CANCELLED);
        reminder.setUpdatedAt(clock.instant());
        return true;
    }

    @Transactional
    public boolean claim(long id, Instant now) {
        return repository.claim(id, now) == 1;
    }

    @Transactional
    public void markDelivered(long id) {
        Reminder reminder = repository.findById(id).orElseThrow();
        if (reminder.getStatus() != ReminderStatus.SENDING) return;
        Instant now = clock.instant();
        reminder.setStatus(ReminderStatus.DELIVERED);
        reminder.setDeliveredAt(now);
        reminder.setUpdatedAt(now);
        reminder.setClaimedAt(null);
        reminder.setLastError(null);
    }

    @Transactional
    public void markFailed(long id, Exception error) {
        Reminder reminder = repository.findById(id).orElseThrow();
        if (reminder.getStatus() != ReminderStatus.SENDING) return;
        int attempts = reminder.getAttemptCount() + 1;
        Instant now = clock.instant();
        reminder.setAttemptCount(attempts);
        reminder.setUpdatedAt(now);
        reminder.setClaimedAt(null);
        reminder.setLastError(limit(error.getMessage(), 2000));
        if (attempts >= MAX_ATTEMPTS) {
            reminder.setStatus(ReminderStatus.FAILED);
            reminder.setNextAttemptAt(null);
        } else {
            reminder.setStatus(ReminderStatus.SCHEDULED);
            long delayMinutes = attempts == 1 ? 1 : 5;
            reminder.setNextAttemptAt(now.plus(Duration.ofMinutes(delayMinutes)));
        }
    }

    @Transactional
    public int recoverStale() {
        Instant now = clock.instant();
        return repository.recoverStale(now.minus(Duration.ofMinutes(5)), now);
    }

    private static String limit(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }
}

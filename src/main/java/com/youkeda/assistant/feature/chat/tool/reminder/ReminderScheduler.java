package com.youkeda.assistant.feature.chat.tool.reminder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class ReminderScheduler {
    private static final Logger log = LoggerFactory.getLogger(ReminderScheduler.class);
    private final ReminderRepository repository;
    private final ReminderService service;
    private final ReminderDeliveryPort sender;

    public ReminderScheduler(ReminderRepository repository, ReminderService service,
                             ReminderDeliveryPort sender) {
        this.repository = repository;
        this.service = service;
        this.sender = sender;
    }

    @Scheduled(fixedDelayString = "${agent.reminder.poll-interval-ms:10000}")
    public void deliverDueReminders() {
        Instant now = Instant.now();
        for (Long id : repository.findDueIds(now, PageRequest.of(0, 100))) {
            if (!service.claim(id, now)) continue;
            Reminder reminder = repository.findById(id).orElse(null);
            if (reminder == null) continue;
            try {
                log.info("📨 发送提醒: reminderId={}, deliveryKey={}, content={}",
                        id, reminder.getDeliveryKey(), reminder.getContent());
                sender.send(reminder);
                service.markDelivered(id);
                log.info("✅ 提醒发送成功: reminderId={}", id);
            } catch (Exception e) {
                log.error("发送提醒失败: reminderId={}, userId={}", id, reminder.getUserId(), e);
                service.markFailed(id, e);
            }
        }
    }

    @Scheduled(fixedDelayString = "${agent.reminder.recovery-interval-ms:60000}")
    public void recoverStaleClaims() {
        int count = service.recoverStale();
        if (count > 0) log.warn("恢复卡住的提醒: count={}", count);
    }
}

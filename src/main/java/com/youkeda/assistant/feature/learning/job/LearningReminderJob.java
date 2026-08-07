package com.youkeda.assistant.feature.learning.job;

import com.youkeda.assistant.feature.learning.application.StudyCoachService;
import com.youkeda.assistant.feature.learning.domain.LearningMessage;
import com.youkeda.assistant.feature.learning.port.LearningMessagePort;
import com.youkeda.assistant.feature.learning.port.LearningPlanRepository;
import com.youkeda.assistant.feature.learning.port.LearningPlanRepository.LearningPlanData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.*;

/**
 * Scheduled job that sends daily reminders and weekly reviews
 * for active learning plans with reminders enabled.
 */
@Component
public final class LearningReminderJob {
    private static final Logger log = LoggerFactory.getLogger(LearningReminderJob.class);

    private final LearningPlanRepository plans;
    private final StudyCoachService service;
    private final LearningMessagePort messages;

    public LearningReminderJob(LearningPlanRepository plans,
                               StudyCoachService service,
                               LearningMessagePort messages) {
        this.plans = plans;
        this.service = service;
        this.messages = messages;
    }

    @Scheduled(fixedDelayString = "${agent.study-coach.poll-interval-ms:60000}")
    public void execute() {
        Instant now = Instant.now();
        for (LearningPlanData plan : plans.findActiveWithReminders()) {
            if (plan.nextReminderAt() == null || plan.nextReminderAt().isAfter(now)) continue;
            try {
                LocalDate today = LocalDate.now(ZoneId.of(plan.zoneId()));
                StringBuilder message = new StringBuilder();
                if (plan.nextWeeklyReviewDate() != null
                        && !plan.nextWeeklyReviewDate().isAfter(today)
                        && !today.equals(plan.lastWeeklyReviewDate())) {
                    message.append(service.weeklyReview(plan.id())).append("\n\n");
                }
                if (!today.equals(plan.lastReminderDate())) {
                    message.append(service.dailyPrompt(plan.id()));
                }
                if (!message.isEmpty()) {
                    var result = messages.send(new LearningMessage(plan.userId(),
                            LearningMessage.MessageType.REMINDER,
                            message.toString().trim(),
                            "study-coach:" + plan.id() + ":" + today));
                    if (result.status()
                            == LearningMessagePort.DeliveryResult.Status.TEMPORARILY_UNAVAILABLE) {
                        throw new IllegalStateException(result.safeError());
                    }
                }
            } catch (Exception e) {
                // ponytail: single-instance scheduler; add DB claims before multi-instance deployment.
                log.error("学习督学发送失败: planId={}, userId={}", plan.id(), plan.userId(), e);
            }
        }
    }
}

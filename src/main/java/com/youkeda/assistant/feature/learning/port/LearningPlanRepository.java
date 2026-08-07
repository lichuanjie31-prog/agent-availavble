package com.youkeda.assistant.feature.learning.port;

import java.util.List;
import java.util.Optional;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

public interface LearningPlanRepository {
    Optional<LearningPlanData> findById(long planId);
    List<LearningPlanData> findActiveByUser(String userId);
    List<LearningPlanData> findByUserIdAndStatusIn(String userId, List<String> statuses);
    Optional<LearningPlanData> findFirstByUserIdAndNameIgnoreCaseAndStatusIn(
            String userId, String name, List<String> statuses);
    List<LearningPlanData> findActiveWithReminders();
    LearningPlanData save(LearningPlanData plan);

    /** Replace all milestones for a plan in one transaction. */
    void replaceMilestones(long planId, List<MilestoneData> milestones);

    record LearningPlanData(
            long id, String userId, String name, String goal, String currentLevel,
            LocalDate startDate, LocalDate deadline, Integer dailyMinutes,
            String status, String pendingAction, String pendingQuestion,
            boolean reminderEnabled, LocalTime reminderTime, String zoneId,
            Instant nextReminderAt, LocalDate nextWeeklyReviewDate,
            LocalDate lastReminderDate, LocalDate lastWeeklyReviewDate,
            LocalDate lastCheckInDate, LocalDateTime createdAt,
            LocalDateTime updatedAt) {

        public LearningPlanData withStatus(String newStatus) {
            return new LearningPlanData(id, userId, name, goal, currentLevel,
                    startDate, deadline, dailyMinutes, newStatus, pendingAction,
                    pendingQuestion, reminderEnabled, reminderTime, zoneId,
                    nextReminderAt, nextWeeklyReviewDate, lastReminderDate,
                    lastWeeklyReviewDate, lastCheckInDate, createdAt, updatedAt);
        }

        public LearningPlanData withPending(String action, String question) {
            return new LearningPlanData(id, userId, name, goal, currentLevel,
                    startDate, deadline, dailyMinutes, status, action,
                    question, reminderEnabled, reminderTime, zoneId,
                    nextReminderAt, nextWeeklyReviewDate, lastReminderDate,
                    lastWeeklyReviewDate, lastCheckInDate, createdAt, updatedAt);
        }

        public LearningPlanData withReminder(boolean enabled, LocalTime time,
                                             Instant nextReminder, LocalDate nextReview) {
            return new LearningPlanData(id, userId, name, goal, currentLevel,
                    startDate, deadline, dailyMinutes, status, pendingAction,
                    pendingQuestion, enabled, time, zoneId,
                    nextReminder, nextReview, lastReminderDate,
                    lastWeeklyReviewDate, lastCheckInDate, createdAt, updatedAt);
        }

        public LearningPlanData withDates(LocalDate start, LocalDate deadline,
                                          LocalDate lastReminder, LocalDate lastWeekly,
                                          LocalDate lastCheckIn, LocalDateTime updated) {
            return new LearningPlanData(id, userId, name, goal, currentLevel,
                    start, deadline, dailyMinutes, status, pendingAction,
                    pendingQuestion, reminderEnabled, reminderTime, zoneId,
                    nextReminderAt, nextWeeklyReviewDate, lastReminder,
                    lastWeekly, lastCheckIn, createdAt, updated);
        }
    }

    record MilestoneData(int weekNumber, String objective, String acceptanceCriteria) {}
}

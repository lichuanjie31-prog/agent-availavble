package com.youkeda.assistant.feature.learning.port;

import java.time.LocalDate;
import java.util.List;

public interface LearningTaskRepository {
    List<LearningTaskData> findByPlanAndDate(long planId, LocalDate date);
    List<LearningTaskData> findByPlanIdAndTaskDateBetween(
            long planId, LocalDate from, LocalDate to);
    List<LearningTaskData> findByPlanIdAndStatusIn(long planId, List<String> statuses);
    LearningTaskData save(LearningTaskData task);
    List<LearningTaskData> saveAll(List<LearningTaskData> tasks);
    void deleteByPlanIdAndTaskDateGreaterThanEqual(long planId, LocalDate date);

    record LearningTaskData(long id, long planId, LocalDate date, String title,
                            String details, int estimatedMinutes, int priority,
                            String status, int completionPercent, String feedback) {

        public LearningTaskData withStatus(String newStatus, int percent, String fb) {
            return new LearningTaskData(id, planId, date, title, details,
                    estimatedMinutes, priority, newStatus, percent, fb);
        }
    }
}

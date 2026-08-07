package com.youkeda.assistant.feature.learning.studycoach;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface StudyTaskRepository extends JpaRepository<StudyTask, Long> {
    List<StudyTask> findByPlanIdAndTaskDateOrderByPriorityAscIdAsc(Long planId, LocalDate taskDate);
    List<StudyTask> findByPlanIdAndTaskDateBetweenOrderByTaskDateAscPriorityAsc(
            Long planId, LocalDate from, LocalDate to);
    List<StudyTask> findByPlanIdAndStatusInOrderByTaskDateAscPriorityAsc(
            Long planId, Collection<StudyTask.Status> statuses);
    void deleteByPlanIdAndTaskDateGreaterThanEqual(Long planId, LocalDate date);
}

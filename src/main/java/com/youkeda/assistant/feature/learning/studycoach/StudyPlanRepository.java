package com.youkeda.assistant.feature.learning.studycoach;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StudyPlanRepository extends JpaRepository<StudyPlan, Long> {
    List<StudyPlan> findByUserIdAndStatusInOrderByUpdatedAtDesc(
            String userId, Collection<StudyPlan.Status> statuses);

    Optional<StudyPlan> findFirstByUserIdAndNameIgnoreCaseAndStatusInOrderByUpdatedAtDesc(
            String userId, String name, Collection<StudyPlan.Status> statuses);

    List<StudyPlan> findByStatusAndReminderEnabledTrue(StudyPlan.Status status);
}

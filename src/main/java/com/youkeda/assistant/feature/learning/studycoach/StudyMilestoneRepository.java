package com.youkeda.assistant.feature.learning.studycoach;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StudyMilestoneRepository extends JpaRepository<StudyMilestone, Long> {
    List<StudyMilestone> findByPlanIdOrderByWeekNumber(Long planId);
    void deleteByPlanId(Long planId);
}

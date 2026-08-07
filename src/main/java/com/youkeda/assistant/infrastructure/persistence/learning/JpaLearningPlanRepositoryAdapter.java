package com.youkeda.assistant.infrastructure.persistence.learning;

import com.youkeda.assistant.feature.learning.studycoach.StudyMilestone;
import com.youkeda.assistant.feature.learning.studycoach.StudyMilestoneRepository;
import com.youkeda.assistant.feature.learning.studycoach.StudyPlan;
import com.youkeda.assistant.feature.learning.studycoach.StudyPlanRepository;
import com.youkeda.assistant.feature.learning.port.LearningPlanRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

@Component
public class JpaLearningPlanRepositoryAdapter implements LearningPlanRepository {
    private static final EnumSet<StudyPlan.Status> OPEN = EnumSet.of(
            StudyPlan.Status.DRAFT, StudyPlan.Status.ACTIVE, StudyPlan.Status.PAUSED);
    private final StudyPlanRepository repository;
    private final StudyMilestoneRepository milestones;

    public JpaLearningPlanRepositoryAdapter(StudyPlanRepository repository,
                                            StudyMilestoneRepository milestones) {
        this.repository = repository;
        this.milestones = milestones;
    }

    @Override public Optional<LearningPlanData> findById(long id) {
        return repository.findById(id).map(JpaLearningPlanRepositoryAdapter::map);
    }

    @Override public List<LearningPlanData> findActiveByUser(String userId) {
        return repository.findByUserIdAndStatusInOrderByUpdatedAtDesc(userId, OPEN)
                .stream().map(JpaLearningPlanRepositoryAdapter::map).toList();
    }

    @Override public List<LearningPlanData> findByUserIdAndStatusIn(
            String userId, List<String> statuses) {
        var jpaStatuses = statuses.stream().map(StudyPlan.Status::valueOf).toList();
        return repository.findByUserIdAndStatusInOrderByUpdatedAtDesc(userId, jpaStatuses)
                .stream().map(JpaLearningPlanRepositoryAdapter::map).toList();
    }

    @Override public Optional<LearningPlanData> findFirstByUserIdAndNameIgnoreCaseAndStatusIn(
            String userId, String name, List<String> statuses) {
        var jpaStatuses = statuses.stream().map(StudyPlan.Status::valueOf).toList();
        return repository
                .findFirstByUserIdAndNameIgnoreCaseAndStatusInOrderByUpdatedAtDesc(
                        userId, name, jpaStatuses)
                .map(JpaLearningPlanRepositoryAdapter::map);
    }

    @Override public List<LearningPlanData> findActiveWithReminders() {
        return repository.findByStatusAndReminderEnabledTrue(StudyPlan.Status.ACTIVE)
                .stream().map(JpaLearningPlanRepositoryAdapter::map).toList();
    }

    @Override public LearningPlanData save(LearningPlanData value) {
        StudyPlan entity = value.id() > 0
                ? repository.findById(value.id()).orElseGet(StudyPlan::new)
                : new StudyPlan();
        entity.setUserId(value.userId());
        entity.setName(value.name());
        entity.setGoal(value.goal());
        entity.setCurrentLevel(value.currentLevel());
        entity.setStartDate(value.startDate());
        entity.setDeadline(value.deadline());
        entity.setDailyMinutes(value.dailyMinutes());
        entity.setStatus(StudyPlan.Status.valueOf(value.status()));
        entity.setPendingAction(StudyPlan.PendingAction.valueOf(value.pendingAction()));
        entity.setPendingQuestion(value.pendingQuestion());
        entity.setReminderEnabled(value.reminderEnabled());
        entity.setReminderTime(value.reminderTime());
        entity.setZoneId(value.zoneId());
        entity.setNextReminderAt(value.nextReminderAt());
        entity.setNextWeeklyReviewDate(value.nextWeeklyReviewDate());
        entity.setLastReminderDate(value.lastReminderDate());
        entity.setLastWeeklyReviewDate(value.lastWeeklyReviewDate());
        entity.setLastCheckInDate(value.lastCheckInDate());
        entity.setCreatedAt(value.createdAt());
        entity.setUpdatedAt(value.updatedAt());
        return map(repository.save(entity));
    }

    @Override
    @Transactional
    public void replaceMilestones(long planId, List<MilestoneData> values) {
        milestones.deleteByPlanId(planId);
        List<StudyMilestone> entities = values.stream().map(v -> {
            StudyMilestone m = new StudyMilestone();
            m.setPlanId(planId);
            m.setWeekNumber(v.weekNumber());
            m.setObjective(v.objective());
            m.setAcceptanceCriteria(v.acceptanceCriteria());
            return m;
        }).toList();
        milestones.saveAll(entities);
    }

    private static LearningPlanData map(StudyPlan value) {
        return new LearningPlanData(value.getId() == null ? 0 : value.getId(),
                value.getUserId(), value.getName(), value.getGoal(),
                value.getCurrentLevel(), value.getStartDate(), value.getDeadline(),
                value.getDailyMinutes(), value.getStatus().name(),
                value.getPendingAction().name(), value.getPendingQuestion(),
                value.isReminderEnabled(), value.getReminderTime(), value.getZoneId(),
                value.getNextReminderAt(), value.getNextWeeklyReviewDate(),
                value.getLastReminderDate(), value.getLastWeeklyReviewDate(),
                value.getLastCheckInDate(), value.getCreatedAt(), value.getUpdatedAt());
    }
}

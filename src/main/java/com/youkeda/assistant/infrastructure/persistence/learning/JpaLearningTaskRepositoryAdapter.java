package com.youkeda.assistant.infrastructure.persistence.learning;

import com.youkeda.assistant.feature.learning.studycoach.StudyTask;
import com.youkeda.assistant.feature.learning.studycoach.StudyTaskRepository;
import com.youkeda.assistant.feature.learning.port.LearningTaskRepository;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Component
public final class JpaLearningTaskRepositoryAdapter implements LearningTaskRepository {
    private final StudyTaskRepository repository;

    public JpaLearningTaskRepositoryAdapter(StudyTaskRepository repository) {
        this.repository = repository;
    }

    @Override public List<LearningTaskData> findByPlanAndDate(long planId, LocalDate date) {
        return repository.findByPlanIdAndTaskDateOrderByPriorityAscIdAsc(planId, date)
                .stream().map(JpaLearningTaskRepositoryAdapter::map).toList();
    }

    @Override public List<LearningTaskData> findByPlanIdAndTaskDateBetween(
            long planId, LocalDate from, LocalDate to) {
        return repository
                .findByPlanIdAndTaskDateBetweenOrderByTaskDateAscPriorityAsc(planId, from, to)
                .stream().map(JpaLearningTaskRepositoryAdapter::map).toList();
    }

    @Override public List<LearningTaskData> findByPlanIdAndStatusIn(
            long planId, List<String> statuses) {
        var jpaStatuses = statuses.stream().map(StudyTask.Status::valueOf).toList();
        return repository.findByPlanIdAndStatusInOrderByTaskDateAscPriorityAsc(planId, jpaStatuses)
                .stream().map(JpaLearningTaskRepositoryAdapter::map).toList();
    }

    @Override public LearningTaskData save(LearningTaskData task) {
        return map(repository.save(entity(task)));
    }

    @Override public List<LearningTaskData> saveAll(List<LearningTaskData> tasks) {
        return repository.saveAll(tasks.stream()
                        .map(JpaLearningTaskRepositoryAdapter::entity).toList())
                .stream().map(JpaLearningTaskRepositoryAdapter::map).toList();
    }

    @Override public void deleteByPlanIdAndTaskDateGreaterThanEqual(
            long planId, LocalDate date) {
        repository.deleteByPlanIdAndTaskDateGreaterThanEqual(planId, date);
    }

    private static StudyTask entity(LearningTaskData value) {
        StudyTask entity = new StudyTask();
        if (value.id() > 0) entity.setId(value.id());
        entity.setPlanId(value.planId());
        entity.setTaskDate(value.date());
        entity.setTitle(value.title());
        entity.setDetails(value.details());
        entity.setEstimatedMinutes(value.estimatedMinutes());
        entity.setPriority(value.priority());
        entity.setStatus(StudyTask.Status.valueOf(value.status()));
        entity.setCompletionPercent(value.completionPercent());
        entity.setFeedback(value.feedback());
        return entity;
    }

    private static LearningTaskData map(StudyTask value) {
        return new LearningTaskData(value.getId() == null ? 0 : value.getId(),
                value.getPlanId(), value.getTaskDate(), value.getTitle(),
                value.getDetails(), value.getEstimatedMinutes(), value.getPriority(),
                value.getStatus().name(), value.getCompletionPercent(),
                value.getFeedback());
    }
}

package com.youkeda.assistant.feature.learning.application.runtime;

import com.youkeda.assistant.feature.learning.domain.diagnosis.KnowledgePointPerformance;
import com.youkeda.assistant.feature.learning.application.review.WeeklyLearningSnapshot;


import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 轻量文件持久化实现，供单机 MVP 跨重启保存课程循环数据。
 */
@Component
@ConditionalOnProperty(
        prefix = "agent.loop.course-learning",
        name = "enabled",
        havingValue = "true"
)
public final class CourseLearningDataStore
        implements CourseLearningDataSource,
        CourseLearningActivityRecorder,
        CourseLearningDeliveryStore {

    private final ObjectMapper objectMapper;
    private final Path dataFile;
    private StoreState state = StoreState.empty();

    public CourseLearningDataStore(
            ObjectMapper objectMapper,
            @Value("${agent.loop.course-learning.data-file:"
                    + ".data/course-learning/state.json}")
            String dataFile
    ) {
        this.objectMapper = objectMapper;
        this.dataFile = Path.of(dataFile)
                .toAbsolutePath()
                .normalize();
    }

    @PostConstruct
    void load() {
        if (!Files.exists(dataFile)) {
            return;
        }
        try {
            state = objectMapper.readValue(
                    dataFile.toFile(),
                    StoreState.class
            );
        } catch (Exception e) {
            throw new IllegalStateException(
                    "无法读取课程学习状态: " + dataFile,
                    e
            );
        }
    }

    public synchronized void upsertPlan(
            CourseLearningPlan plan
    ) {
        state.plans().put(plan.courseId(), plan);
        persist();
    }

    public synchronized void replacePerformances(
            String courseId,
            List<KnowledgePointPerformance> values
    ) {
        state.performances().put(courseId, List.copyOf(values));
        persist();
    }

    public synchronized void upsertSnapshot(
            WeeklyLearningSnapshot snapshot
    ) {
        state.snapshots().put(
                snapshotKey(
                        snapshot.courseId(),
                        snapshot.weekStart()
                ),
                snapshot
        );
        persist();
    }

    public synchronized void setExamDate(
            String courseId,
            LocalDate examDate
    ) {
        state.examDates().put(courseId, examDate);
        persist();
    }

    @Override
    public synchronized void recordActivity(
            CourseLearningActivity activity
    ) {
        if (state.activities().putIfAbsent(
                activity.id(),
                activity
        ) == null) {
            persist();
        }
    }

    @Override
    public synchronized WeeklyLearningActivity weeklyActivity(
            String courseId,
            LocalDate weekStart
    ) {
        LocalDate weekEnd = weekStart.plusDays(7);
        int materials = 0;
        int planned = 0;
        int completed = 0;
        int wrongQuestions = 0;
        for (CourseLearningActivity activity :
                state.activities().values()) {
            if (!courseId.equals(activity.courseId())
                    || activity.occurredOn().isBefore(weekStart)
                    || !activity.occurredOn().isBefore(weekEnd)) {
                continue;
            }
            switch (activity.type()) {
                case MATERIAL_INDEXED ->
                        materials += activity.quantity();
                case TASK_PLANNED ->
                        planned += activity.quantity();
                case TASK_COMPLETED ->
                        completed += activity.quantity();
                case WRONG_QUESTION_ADDED ->
                        wrongQuestions += activity.quantity();
            }
        }
        return new WeeklyLearningActivity(
                courseId,
                weekStart,
                materials,
                planned,
                completed,
                wrongQuestions
        );
    }

    @Override
    public synchronized CourseLearningMessageDelivery prepare(
            String receiver,
            String message,
            String idempotencyKey,
            Instant now
    ) {
        CourseLearningMessageDelivery existing =
                state.deliveries().get(idempotencyKey);
        if (existing != null) {
            return existing;
        }
        CourseLearningMessageDelivery created =
                CourseLearningMessageDelivery.pending(
                        idempotencyKey,
                        receiver,
                        message,
                        now
                );
        state.deliveries().put(idempotencyKey, created);
        persist();
        return created;
    }

    @Override
    public synchronized void markDelivered(
            String idempotencyKey,
            Instant now
    ) {
        CourseLearningMessageDelivery current =
                requireDelivery(idempotencyKey);
        state.deliveries().put(
                idempotencyKey,
                new CourseLearningMessageDelivery(
                        current.idempotencyKey(),
                        current.receiver(),
                        current.message(),
                        CourseLearningDeliveryStatus.DELIVERED,
                        current.retryCount(),
                        current.createdAt(),
                        now,
                        now,
                        null
                )
        );
        persist();
    }

    @Override
    public synchronized void markFailed(
            String idempotencyKey,
            String error,
            Instant now
    ) {
        CourseLearningMessageDelivery current =
                requireDelivery(idempotencyKey);
        state.deliveries().put(
                idempotencyKey,
                new CourseLearningMessageDelivery(
                        current.idempotencyKey(),
                        current.receiver(),
                        current.message(),
                        CourseLearningDeliveryStatus.FAILED,
                        current.retryCount() + 1,
                        current.createdAt(),
                        now,
                        null,
                        error
                )
        );
        persist();
    }

    @Override
    public synchronized Optional<CourseLearningMessageDelivery> delivery(
            String idempotencyKey
    ) {
        return Optional.ofNullable(
                state.deliveries().get(idempotencyKey)
        );
    }

    @Override
    public synchronized List<CourseLearningMessageDelivery>
    pendingDeliveries() {
        return state.deliveries().values().stream()
                .filter(value -> value.status()
                        != CourseLearningDeliveryStatus.DELIVERED)
                .toList();
    }

    private CourseLearningMessageDelivery requireDelivery(
            String idempotencyKey
    ) {
        CourseLearningMessageDelivery value =
                state.deliveries().get(idempotencyKey);
        if (value == null) {
            throw new IllegalArgumentException(
                    "消息发送记录不存在: " + idempotencyKey
            );
        }
        return value;
    }

    @Override
    public synchronized Optional<WeeklyLearningSnapshot> weeklySnapshot(
            String courseId,
            LocalDate weekStart
    ) {
        return Optional.ofNullable(
                state.snapshots().get(
                        snapshotKey(courseId, weekStart)
                )
        );
    }

    @Override
    public synchronized List<KnowledgePointPerformance> performances(
            String courseId
    ) {
        return state.performances().getOrDefault(
                courseId,
                List.of()
        );
    }

    @Override
    public synchronized Optional<LocalDate> examDate(
            String courseId
    ) {
        return Optional.ofNullable(
                state.examDates().get(courseId)
        );
    }

    @Override
    public synchronized List<CourseLearningPlan> activePlans() {
        return List.copyOf(state.plans().values());
    }

    private void persist() {
        try {
            Path parent = dataFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path temporary = dataFile.resolveSibling(
                    dataFile.getFileName() + ".tmp"
            );
            objectMapper.writerWithDefaultPrettyPrinter()
                    .writeValue(temporary.toFile(), state);
            try {
                Files.move(
                        temporary,
                        dataFile,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE
                );
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(
                        temporary,
                        dataFile,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING
                );
            }
        } catch (Exception e) {
            throw new IllegalStateException(
                    "无法保存课程学习状态: " + dataFile,
                    e
            );
        }
    }

    private static String snapshotKey(
            String courseId,
            LocalDate weekStart
    ) {
        return courseId + ":" + weekStart;
    }

    public record StoreState(
            Map<String, CourseLearningPlan> plans,
            Map<String, List<KnowledgePointPerformance>> performances,
            Map<String, WeeklyLearningSnapshot> snapshots,
            Map<String, LocalDate> examDates,
            Map<String, CourseLearningActivity> activities,
            Map<String, CourseLearningMessageDelivery> deliveries
    ) {
        public StoreState {
            plans = new LinkedHashMap<>(
                    plans == null ? Map.of() : plans
            );
            performances = new LinkedHashMap<>(
                    performances == null ? Map.of() : performances
            );
            snapshots = new LinkedHashMap<>(
                    snapshots == null ? Map.of() : snapshots
            );
            examDates = new LinkedHashMap<>(
                    examDates == null ? Map.of() : examDates
            );
            activities = new LinkedHashMap<>(
                    activities == null ? Map.of() : activities
            );
            deliveries = new LinkedHashMap<>(
                    deliveries == null ? Map.of() : deliveries
            );
        }

        static StoreState empty() {
            return new StoreState(
                    Map.of(),
                    Map.of(),
                    Map.of(),
                    Map.of(),
                    Map.of(),
                    Map.of()
            );
        }
    }
}

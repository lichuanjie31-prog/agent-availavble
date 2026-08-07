package com.youkeda.assistant.feature.learning.application.studyplan;

import com.youkeda.assistant.feature.learning.domain.diagnosis.CourseWeaknessService;
import com.youkeda.assistant.feature.learning.domain.diagnosis.WeaknessAssessment;
import com.youkeda.assistant.feature.learning.application.review.WeeklyLearningReviewAgentLoop;
import com.youkeda.assistant.feature.learning.application.runtime.CourseLearningDataSource;
import com.youkeda.assistant.feature.learning.application.runtime.CourseLearningActivity;
import com.youkeda.assistant.feature.learning.application.runtime.CourseLearningActivityRecorder;
import com.youkeda.assistant.feature.learning.application.runtime.CourseLearningActivityType;
import com.youkeda.assistant.feature.learning.application.runtime.CourseLearningMessageSender;
import com.youkeda.assistant.feature.learning.application.runtime.CourseLearningMessageTemporarilyUnavailableException;


import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoop;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopContext;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopResult;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

public final class DailyStudyTaskAgentLoop implements AgentLoop {

    private static final Logger log = LoggerFactory.getLogger(DailyStudyTaskAgentLoop.class);

    public static final String AVAILABLE_MINUTES = "availableMinutes";

    private final CourseLearningDataSource dataSource;
    private final CourseWeaknessService weaknessService;
    private final DailyStudyTaskPlanner taskPlanner;
    private final PracticeResourceProvider resourceProvider;
    private final CourseLearningMessageSender messageSender;
    private final CourseLearningActivityRecorder activityRecorder;
    private final Clock clock;

    public DailyStudyTaskAgentLoop(
            CourseLearningDataSource dataSource,
            CourseWeaknessService weaknessService,
            DailyStudyTaskPlanner taskPlanner,
            CourseLearningMessageSender messageSender,
            Clock clock
    ) {
        this(
                dataSource,
                weaknessService,
                taskPlanner,
                ignored -> "",
                messageSender,
                CourseLearningActivityRecorder.NO_OP,
                clock
        );
    }

    public DailyStudyTaskAgentLoop(
            CourseLearningDataSource dataSource,
            CourseWeaknessService weaknessService,
            DailyStudyTaskPlanner taskPlanner,
            PracticeResourceProvider resourceProvider,
            CourseLearningMessageSender messageSender,
            Clock clock
    ) {
        this(
                dataSource,
                weaknessService,
                taskPlanner,
                resourceProvider,
                messageSender,
                CourseLearningActivityRecorder.NO_OP,
                clock
        );
    }

    public DailyStudyTaskAgentLoop(
            CourseLearningDataSource dataSource,
            CourseWeaknessService weaknessService,
            DailyStudyTaskPlanner taskPlanner,
            PracticeResourceProvider resourceProvider,
            CourseLearningMessageSender messageSender,
            CourseLearningActivityRecorder activityRecorder,
            Clock clock
    ) {
        this.dataSource = Objects.requireNonNull(dataSource);
        this.weaknessService = Objects.requireNonNull(weaknessService);
        this.taskPlanner = Objects.requireNonNull(taskPlanner);
        this.resourceProvider = Objects.requireNonNull(resourceProvider);
        this.messageSender = Objects.requireNonNull(messageSender);
        this.activityRecorder = Objects.requireNonNull(activityRecorder);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public String id() {
        return "daily_study_task";
    }

    @Override
    public AgentLoopResult execute(AgentLoopContext context) {
        try {
            String accountId = context
                    .attribute(WeeklyLearningReviewAgentLoop.ACCOUNT_ID, String.class)
                    .orElse(null);
            String courseId = context
                    .attribute(WeeklyLearningReviewAgentLoop.COURSE_ID, String.class)
                    .orElse(null);
            if (accountId == null || courseId == null) {
                return AgentLoopResult.paused(
                        "缺少账号或课程信息。",
                        Map.of("required", "accountId,courseId")
                );
            }

            int availableMinutes = context
                    .attribute(AVAILABLE_MINUTES, Number.class)
                    .map(Number::intValue)
                    .orElse(45);
            LocalDate today = LocalDate.now(clock);
            int daysUntilExam = dataSource.examDate(courseId)
                    .map(value -> (int) ChronoUnit.DAYS.between(today, value))
                    .orElse(30);
            List<WeaknessAssessment> assessments =
                    weaknessService.assess(
                            dataSource.performances(courseId),
                            daysUntilExam
                    );
            if (assessments.isEmpty()) {
                return AgentLoopResult.paused(
                        "缺少作业或错题记录，暂时无法生成针对性任务。",
                        Map.of("courseId", courseId)
                );
            }

            List<DailyStudyTask> tasks =
                    taskPlanner.plan(assessments, availableMinutes);
            String message = tasks.stream()
                    .map(value -> formatTask(
                            value,
                            assessments,
                            today
                    ))
                    .collect(Collectors.joining(
                            "\n",
                            "今日学习任务\n",
                            ""
                    ));
            String idempotencyKey = "daily:%s:%s".formatted(
                    courseId,
                    today
            );
            activityRecorder.recordActivity(
                    new CourseLearningActivity(
                            "planned:" + idempotencyKey,
                            courseId,
                            today,
                            CourseLearningActivityType.TASK_PLANNED,
                            tasks.size()
                    )
            );
            try {
                messageSender.send(
                        accountId,
                        message,
                        idempotencyKey
                );
                return AgentLoopResult.completed(message);
            } catch (CourseLearningMessageTemporarilyUnavailableException e) {
                return AgentLoopResult.paused(
                        "每日任务已生成，等待重新发送。",
                        Map.of(
                                "courseId", courseId,
                                "date", today.toString(),
                                "idempotencyKey", idempotencyKey
                        )
                );
            }
        } catch (Exception e) {
            log.error("每日学习任务执行异常: {}", e.getMessage(), e);
            return AgentLoopResult.failed("每日任务暂时无法生成，请稍后重试。");
        }
    }

    private String formatTask(
            DailyStudyTask task,
            List<WeaknessAssessment> assessments,
            LocalDate date
    ) {
        String knowledgePointName = assessments.stream()
                .filter(value -> value.knowledgePointId()
                        .equals(task.knowledgePointId()))
                .map(WeaknessAssessment::name)
                .findFirst()
                .orElse(task.knowledgePointId());
        String resource =
                resourceProvider.findPractice(knowledgePointName);
        String taskId = date + ":" + task.knowledgePointId();
        String base = "- [任务ID：%s] %s：%d题，约%d分钟".formatted(
                taskId,
                task.title(),
                task.practiceCount(),
                task.estimatedMinutes()
        );
        return resource == null || resource.isBlank()
                ? base
                : base + "\n  配套练习：" + resource;
    }
}

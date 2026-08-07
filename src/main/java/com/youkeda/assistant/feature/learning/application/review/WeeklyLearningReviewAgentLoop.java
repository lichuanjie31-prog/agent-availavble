package com.youkeda.assistant.feature.learning.application.review;

import com.youkeda.assistant.feature.learning.domain.diagnosis.CourseWeaknessService;
import com.youkeda.assistant.feature.learning.domain.diagnosis.WeaknessAssessment;
import com.youkeda.assistant.feature.learning.application.runtime.CourseLearningDataSource;
import com.youkeda.assistant.feature.learning.application.runtime.CourseLearningMessageSender;
import com.youkeda.assistant.feature.learning.application.runtime.CourseLearningMessageTemporarilyUnavailableException;


import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoop;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopContext;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopResult;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.Map;
import java.util.List;
import java.util.Objects;

public final class WeeklyLearningReviewAgentLoop
        implements AgentLoop {

    private static final Logger log = LoggerFactory.getLogger(WeeklyLearningReviewAgentLoop.class);

    public static final String ACCOUNT_ID = "accountId";
    public static final String COURSE_ID = "courseId";
    public static final String WEEK_START = "weekStart";

    private final CourseLearningDataSource dataSource;
    private final WeeklyLearningReviewService reviewService;
    private final CourseLearningMessageSender messageSender;
    private final Clock clock;
    private final CourseWeaknessService weaknessService;

    public WeeklyLearningReviewAgentLoop(
            CourseLearningDataSource dataSource,
            WeeklyLearningReviewService reviewService,
            CourseLearningMessageSender messageSender,
            Clock clock
    ) {
        this(
                dataSource,
                reviewService,
                messageSender,
                clock,
                null
        );
    }

    public WeeklyLearningReviewAgentLoop(
            CourseLearningDataSource dataSource,
            WeeklyLearningReviewService reviewService,
            CourseLearningMessageSender messageSender,
            Clock clock,
            CourseWeaknessService weaknessService
    ) {
        this.dataSource = Objects.requireNonNull(dataSource);
        this.reviewService = Objects.requireNonNull(reviewService);
        this.messageSender = Objects.requireNonNull(messageSender);
        this.clock = Objects.requireNonNull(clock);
        this.weaknessService = weaknessService;
    }

    @Override
    public String id() {
        return "weekly_learning_review";
    }

    @Override
    public AgentLoopResult execute(AgentLoopContext context) {
        try {
            String accountId = context
                    .attribute(ACCOUNT_ID, String.class)
                    .orElse(null);
            String courseId = context
                    .attribute(COURSE_ID, String.class)
                    .orElse(null);
            if (accountId == null || courseId == null) {
                return AgentLoopResult.paused(
                        "缺少账号或课程信息，无法生成周复盘。",
                        Map.of("required", "accountId,courseId")
                );
            }

            LocalDate weekStart = context
                    .attribute(WEEK_START, LocalDate.class)
                    .orElseGet(() -> LocalDate.now(clock)
                            .with(TemporalAdjusters.previousOrSame(
                                    DayOfWeek.MONDAY
                            )));

            WeeklyLearningSnapshot current = resolveSnapshot(
                    courseId,
                    weekStart
            );
            if (current == null) {
                return AgentLoopResult.paused(
                        "本周学习素材不足，请补充课件、错题或任务记录。",
                        Map.of(
                                COURSE_ID, courseId,
                                WEEK_START, weekStart.toString()
                        )
                );
            }

            WeeklyLearningSnapshot previous = resolveSnapshot(
                    courseId,
                    weekStart.minusWeeks(1)
            );
            String report = reviewService.generate(current, previous);
            String idempotencyKey = "weekly:%s:%s".formatted(
                    courseId,
                    weekStart
            );
            try {
                messageSender.send(accountId, report, idempotencyKey);
                return AgentLoopResult.completed(report);
            } catch (CourseLearningMessageTemporarilyUnavailableException e) {
                return AgentLoopResult.paused(
                        "周复盘已经生成，等待重新发送。",
                        Map.of(
                                ACCOUNT_ID, accountId,
                                COURSE_ID, courseId,
                                WEEK_START, weekStart.toString(),
                                "idempotencyKey", idempotencyKey
                        )
                );
            }
        } catch (Exception e) {
            log.error("周复盘执行异常: {}", e.getMessage(), e);
            return AgentLoopResult.failed("周复盘暂时无法生成，请稍后重试。");
        }
    }

    private WeeklyLearningSnapshot resolveSnapshot(
            String courseId,
            LocalDate weekStart
    ) {
        var activity = dataSource.weeklyActivity(
                courseId,
                weekStart
        );
        if (!activity.hasEvidence()) {
            return dataSource.weeklySnapshot(
                    courseId,
                    weekStart
            ).orElse(null);
        }

        int daysUntilExam = dataSource.examDate(courseId)
                .map(value -> (int) ChronoUnit.DAYS.between(
                        weekStart.plusDays(6),
                        value
                ))
                .orElse(30);
        var weaknesses = weaknessService == null
                ? List.<WeaknessAssessment>of()
                : weaknessService.assess(
                        dataSource.performances(courseId),
                        daysUntilExam
                );
        return new WeeklyLearningSnapshot(
                courseId,
                weekStart,
                activity.newMaterialCount(),
                activity.plannedTaskCount(),
                activity.completedTaskCount(),
                activity.wrongQuestionCount(),
                weaknesses
        );
    }
}

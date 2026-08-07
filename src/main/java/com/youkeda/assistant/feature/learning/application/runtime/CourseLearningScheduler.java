package com.youkeda.assistant.feature.learning.application.runtime;

import com.youkeda.assistant.feature.learning.application.review.ExamSprintAgentLoop;
import com.youkeda.assistant.feature.learning.application.review.WeeklyLearningReviewAgentLoop;
import com.youkeda.assistant.feature.learning.application.studyplan.DailyStudyTaskAgentLoop;


import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopContext;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;

@Component
@ConditionalOnProperty(
        prefix = "agent.loop.course-learning",
        name = "enabled",
        havingValue = "true"
)
@ConditionalOnBean({
        CourseLearningDataSource.class,
        DailyStudyTaskAgentLoop.class,
        WeeklyLearningReviewAgentLoop.class,
        ExamSprintAgentLoop.class
})
public final class CourseLearningScheduler {

    private static final Logger log =
            LoggerFactory.getLogger(CourseLearningScheduler.class);

    private final CourseLearningDataSource dataSource;
    private final DailyStudyTaskAgentLoop dailyLoop;
    private final WeeklyLearningReviewAgentLoop weeklyLoop;
    private final ExamSprintAgentLoop examLoop;
    private final CourseLearningMessageSender messageSender;
    private final Clock clock;

    public CourseLearningScheduler(
            CourseLearningDataSource dataSource,
            DailyStudyTaskAgentLoop dailyLoop,
            WeeklyLearningReviewAgentLoop weeklyLoop,
            ExamSprintAgentLoop examLoop,
            CourseLearningMessageSender messageSender,
            Clock courseLearningClock
    ) {
        this.dataSource = dataSource;
        this.dailyLoop = dailyLoop;
        this.weeklyLoop = weeklyLoop;
        this.examLoop = examLoop;
        this.messageSender = messageSender;
        this.clock = courseLearningClock;
    }

    @Scheduled(
            cron = "${agent.loop.course-learning.schedule-cron:0 0 8 * * *}"
    )
    public void runDueTasks() {
        messageSender.retryPendingMessages();
        LocalDate today = LocalDate.now(clock);
        for (CourseLearningPlan plan : dataSource.activePlans()) {
            Map<String, Object> attributes = Map.of(
                    WeeklyLearningReviewAgentLoop.ACCOUNT_ID,
                    plan.accountId(),
                    WeeklyLearningReviewAgentLoop.COURSE_ID,
                    plan.courseId(),
                    DailyStudyTaskAgentLoop.AVAILABLE_MINUTES,
                    plan.availableMinutes()
            );
            executeAndTrace(
                    dailyLoop.id(),
                    plan.courseId(),
                    () -> dailyLoop.execute(
                            new AgentLoopContext(
                                    "生成每日学习任务",
                                    attributes
                            )
                    )
            );
            executeAndTrace(
                    examLoop.id(),
                    plan.courseId(),
                    () -> examLoop.execute(
                            new AgentLoopContext(
                                    "检查考前冲刺计划",
                                    attributes
                            )
                    )
            );
            if (today.getDayOfWeek() == plan.weeklyReviewDay()) {
                executeAndTrace(
                        weeklyLoop.id(),
                        plan.courseId(),
                        () -> weeklyLoop.execute(
                                new AgentLoopContext(
                                        "生成每周学习复盘",
                                        attributes
                                )
                        )
                );
            }
        }
    }

    private void executeAndTrace(
            String loopId,
            String courseId,
            java.util.function.Supplier<AgentLoopResult> action
    ) {
        long startedAt = System.nanoTime();
        try {
            AgentLoopResult result = action.get();
            long elapsedMs =
                    (System.nanoTime() - startedAt) / 1_000_000;
            log.info(
                    "courseLoop completed: loopId={}, courseId={}, status={}, elapsedMs={}",
                    loopId,
                    courseId,
                    result.status(),
                    elapsedMs
            );
        } catch (RuntimeException e) {
            log.error(
                    "courseLoop failed: loopId={}, courseId={}",
                    loopId,
                    courseId,
                    e
            );
        }
    }
}

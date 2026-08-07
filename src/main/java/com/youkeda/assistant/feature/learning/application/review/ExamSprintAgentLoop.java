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
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class ExamSprintAgentLoop implements AgentLoop {

    private static final Logger log = LoggerFactory.getLogger(ExamSprintAgentLoop.class);

    private final CourseLearningDataSource dataSource;
    private final CourseWeaknessService weaknessService;
    private final ExamSprintService sprintService;
    private final CourseLearningMessageSender messageSender;
    private final Clock clock;

    public ExamSprintAgentLoop(
            CourseLearningDataSource dataSource,
            CourseWeaknessService weaknessService,
            ExamSprintService sprintService,
            CourseLearningMessageSender messageSender,
            Clock clock
    ) {
        this.dataSource = Objects.requireNonNull(dataSource);
        this.weaknessService = Objects.requireNonNull(weaknessService);
        this.sprintService = Objects.requireNonNull(sprintService);
        this.messageSender = Objects.requireNonNull(messageSender);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public String id() {
        return "exam_sprint_review";
    }

    @Override
    public AgentLoopResult execute(AgentLoopContext context) {
        try {
            // === 补全 === 检查必需属性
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

            LocalDate examDate = dataSource
                    .examDate(courseId)
                    .orElse(null);
            if (examDate == null) {
                return AgentLoopResult.paused(
                        "尚未设置考试时间。",
                        Map.of("courseId", courseId)
                );
            }

            LocalDate today = LocalDate.now(clock);
            if (!sprintService.shouldGenerate(today, examDate)) {
                return AgentLoopResult.completed("尚未进入考前三天冲刺期。");
            }

            int days = (int) ChronoUnit.DAYS.between(today, examDate);
            List<WeaknessAssessment> weaknesses =
                    weaknessService.assess(
                            dataSource.performances(courseId),
                            days
                    );
            String report = sprintService.generate(
                    today,
                    examDate,
                    weaknesses
            );
            String idempotencyKey = "exam:%s:%s".formatted(
                    courseId,
                    examDate
            );
            try {
                messageSender.send(accountId, report, idempotencyKey);
                return AgentLoopResult.completed(report);
            } catch (CourseLearningMessageTemporarilyUnavailableException e) {
                return AgentLoopResult.paused(
                        "冲刺简报已生成，等待重新发送。",
                        Map.of(
                                "courseId", courseId,
                                "examDate", examDate.toString(),
                                "idempotencyKey", idempotencyKey
                        )
                );
            }
        } catch (Exception e) {
            log.error("考前冲刺执行异常: {}", e.getMessage(), e);
            return AgentLoopResult.failed("考前冲刺暂时无法处理，请稍后重试。");
        }
    }
}

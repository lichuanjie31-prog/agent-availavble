package com.youkeda.assistant.feature.learning.studycoach;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.*;

@Entity
@Table(name = "study_plan", indexes = {
        @Index(name = "idx_study_plan_user_status", columnList = "userId,status"),
        @Index(name = "idx_study_plan_schedule", columnList = "status,reminderEnabled,nextReminderAt")
})
@Getter
@Setter
public class StudyPlan {
    public enum Status { DRAFT, ACTIVE, PAUSED, COMPLETED, CANCELLED }
    public enum PendingAction { NONE, GOAL, LEVEL, DEADLINE, DAILY_MINUTES, CONFIRM_PLAN, REMINDER_CONSENT, REMINDER_TIME }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 191)
    private String userId;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 1000)
    private String goal;

    @Column(length = 1000)
    private String currentLevel;

    private LocalDate startDate;
    private LocalDate deadline;
    private Integer dailyMinutes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PendingAction pendingAction;

    @Column(length = 500)
    private String pendingQuestion;

    @Column(nullable = false)
    private boolean reminderEnabled;

    private LocalTime reminderTime;

    @Column(nullable = false, length = 64)
    private String zoneId = "Asia/Shanghai";

    private Instant nextReminderAt;
    private LocalDate nextWeeklyReviewDate;
    private LocalDate lastReminderDate;
    private LocalDate lastWeeklyReviewDate;
    private LocalDate lastCheckInDate;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @Version
    private long version;
}

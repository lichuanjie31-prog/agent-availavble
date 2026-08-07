package com.youkeda.assistant.feature.learning.studycoach;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Entity
@Table(name = "study_task", indexes =
        @Index(name = "idx_study_task_plan_date", columnList = "planId,taskDate"))
@Getter
@Setter
public class StudyTask {
    public enum Status { PENDING, COMPLETED, PARTIAL, MISSED, SKIPPED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long planId;

    @Column(nullable = false)
    private LocalDate taskDate;

    @Column(nullable = false, length = 300)
    private String title;

    @Column(length = 1000)
    private String details;

    @Column(nullable = false)
    private int estimatedMinutes;

    @Column(nullable = false)
    private int priority;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(nullable = false)
    private int completionPercent;

    @Column(length = 1000)
    private String feedback;
}

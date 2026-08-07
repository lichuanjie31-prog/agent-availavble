package com.youkeda.assistant.feature.learning.studycoach;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "study_milestone",
        uniqueConstraints = @UniqueConstraint(name = "uk_study_milestone_week",
                columnNames = {"planId", "weekNumber"}))
@Getter
@Setter
public class  StudyMilestone {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long planId;

    @Column(nullable = false)
    private int weekNumber;

    @Column(nullable = false, length = 500)
    private String objective;

    @Column(nullable = false, length = 500)
    private String acceptanceCriteria;
}

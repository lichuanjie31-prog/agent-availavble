package com.youkeda.assistant.feature.learning.domain.diagnosis;


import java.util.Comparator;
import java.util.List;

/**
 * 用确定性指标生成可解释的知识薄弱度。
 */
public final class CourseWeaknessService {

    public List<WeaknessAssessment> assess(
            List<KnowledgePointPerformance> performances,
            int daysUntilExam
    ) {
        double urgency = daysUntilExam <= 3
                ? 1.0
                : daysUntilExam <= 7 ? 0.6 : 0.2;

        return performances.stream()
                .map(value -> assess(value, urgency))
                .sorted(Comparator.comparingDouble(
                        WeaknessAssessment::score
                ).reversed())
                .toList();
    }

    private WeaknessAssessment assess(
            KnowledgePointPerformance value,
            double urgency
    ) {
        double wrongRate = value.attempts() == 0
                ? 0
                : (double) value.wrongAnswers() / value.attempts();
        double repeatedRate = value.wrongAnswers() == 0
                ? 0
                : (double) value.repeatedWrongAnswers()
                / value.wrongAnswers();

        double score = 100 * (
                wrongRate * 0.40
                        + repeatedRate * 0.25
                        + value.importance() * 0.20
                        + urgency * 0.15
        );

        String evidence = "%d次练习中答错%d次，重复错%d次"
                .formatted(
                        value.attempts(),
                        value.wrongAnswers(),
                        value.repeatedWrongAnswers()
                );

        return new WeaknessAssessment(
                value.knowledgePointId(),
                value.name(),
                Math.round(score * 10.0) / 10.0,
                evidence
        );
    }
}

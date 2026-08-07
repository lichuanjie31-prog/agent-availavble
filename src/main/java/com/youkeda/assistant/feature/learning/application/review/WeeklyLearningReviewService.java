package com.youkeda.assistant.feature.learning.application.review;

import com.youkeda.assistant.feature.learning.domain.diagnosis.WeaknessAssessment;


import java.util.stream.Collectors;

public final class WeeklyLearningReviewService {

    public String generate(
            WeeklyLearningSnapshot current,
            WeeklyLearningSnapshot previous
    ) {
        int completionRate = current.plannedTaskCount() == 0
                ? 0
                : current.completedTaskCount() * 100
                / current.plannedTaskCount();
        double currentRisk = topRisk(current);
        double previousRisk = previous == null ? currentRisk : topRisk(previous);
        String trend = currentRisk < previousRisk
                ? "薄弱点风险下降"
                : currentRisk > previousRisk
                ? "薄弱点风险上升"
                : "薄弱点风险基本不变";

        String topWeaknesses = current.weaknesses().stream()
                .limit(3)
                .map(value -> "%s（%.1f分，%s）".formatted(
                        value.name(),
                        value.score(),
                        value.evidence()
                ))
                .collect(Collectors.joining("；"));

        if (topWeaknesses.isBlank()) {
            topWeaknesses = "本周暂无足够错题证据";
        }

        return """
                本周学习复盘
                - 新增课程资料：%d份
                - 学习任务完成：%d/%d（%d%%）
                - 新增错题记录：%d道
                - 变化趋势：%s
                - 重点薄弱项：%s
                - 下周建议：优先处理排名最高的薄弱点，并用新练习重新评估。
                """.formatted(
                current.newMaterialCount(),
                current.completedTaskCount(),
                current.plannedTaskCount(),
                completionRate,
                current.wrongQuestionCount(),
                trend,
                topWeaknesses
        ).trim();
    }

    private double topRisk(WeeklyLearningSnapshot value) {
        return value.weaknesses().stream()
                .mapToDouble(WeaknessAssessment::score)
                .max()
                .orElse(0);
    }
}

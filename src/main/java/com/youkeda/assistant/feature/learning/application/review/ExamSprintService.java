package com.youkeda.assistant.feature.learning.application.review;

import com.youkeda.assistant.feature.learning.domain.diagnosis.WeaknessAssessment;


import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

public final class ExamSprintService {

    public boolean shouldGenerate(
            LocalDate today,
            LocalDate examDate
    ) {
        long days = ChronoUnit.DAYS.between(today, examDate);
        return days >= 0 && days <= 3;
    }

    public String generate(
            LocalDate today,
            LocalDate examDate,
            List<WeaknessAssessment> weaknesses
    ) {
        if (!shouldGenerate(today, examDate)) {
            throw new IllegalStateException(
                    "exam sprint is only available within 3 days"
            );
        }

        StringBuilder result = new StringBuilder(
                "考前三天冲刺计划\n"
        );
        int day = 1;
        for (WeaknessAssessment weakness :
                weaknesses.stream().limit(3).toList()) {
            result.append("第")
                    .append(day++)
                    .append("天：复习")
                    .append(weakness.name())
                    .append("，完成错题回看和针对性练习。\n");
        }
        result.append("考试当天：只回顾高频错题与公式，不扩展新内容。");
        return result.toString();
    }
}

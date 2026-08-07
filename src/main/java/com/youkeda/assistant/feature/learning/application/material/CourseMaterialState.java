package com.youkeda.assistant.feature.learning.application.material;


import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialStep;
import java.util.Objects;

public record CourseMaterialState(
        String fileId,//在处理什么文件
        String courseId,//课程
        String textId,
        CourseMaterialStep currentStep,//到达哪里
        int retryCount//重试次数
) {
    public CourseMaterialState(
            String fileId,
            String courseId,
            CourseMaterialStep currentStep,
            int retryCount
    ) {
        this(
                fileId,
                courseId,
                null,
                currentStep,
                retryCount
        );
    }

    public CourseMaterialState {
        currentStep = Objects.requireNonNull(
                currentStep,
                "currentStep must not be null"
        );

        if (retryCount < 0) {
            throw new IllegalArgumentException(
                    "retryCount must not be negative"
            );
        }
    }
}

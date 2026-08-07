package com.youkeda.assistant.feature.learning.application.material;

import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialStep;

public class CourseMaterialInputValidator {
    public CourseMaterialState validate(
            String fileId,
            String courseId
    ) {
        if (isBlank(fileId)){
            return new CourseMaterialState(
                    null,
                    null,
                    CourseMaterialStep.WAITING_FOR_FILE,
                    0
            );
        }
        if (isBlank(courseId)) {
            return new CourseMaterialState(
                    fileId,
                    null,
                    CourseMaterialStep.WAITING_FOR_COURSE,
                    0
            );
        }

        return new CourseMaterialState(
                fileId,
                courseId,
                CourseMaterialStep.PARSING_DOCUMENT,
                0
        );
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

}


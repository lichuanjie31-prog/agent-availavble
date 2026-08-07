package com.youkeda.assistant.feature.learning.domain.material;

public enum CourseMaterialStep {
    VALIDATE_INPUT,
    WAITING_FOR_FILE,
    WAITING_FOR_COURSE,
    PARSING_DOCUMENT,
    WAITING_FOR_OCR,
    INDEXING,
    WAITING_FOR_INDEX,
    COMPLETED
}

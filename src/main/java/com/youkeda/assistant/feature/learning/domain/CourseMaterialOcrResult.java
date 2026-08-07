package com.youkeda.assistant.feature.learning.domain;

/** OCR result with a domain status and no provider response object. */
public record CourseMaterialOcrResult(Status status, String text, String safeError) {
    public CourseMaterialOcrResult {
        if (status == null) throw new IllegalArgumentException("status must not be null");
        text = text == null ? "" : text;
        safeError = safeError == null ? "" : safeError;
    }

    public enum Status { EXTRACTED, FILE_NOT_FOUND, TEXT_EMPTY, TEMPORARILY_UNAVAILABLE }
}

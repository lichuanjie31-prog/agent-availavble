package com.youkeda.assistant.feature.learning.domain;

/** Metadata reference used instead of carrying material bytes in runtime state. */
public record CourseMaterialReference(
        String materialId, String courseId, String fileName, String mediaType) {
    public CourseMaterialReference {
        if (materialId == null || materialId.isBlank()) {
            throw new IllegalArgumentException("materialId must not be blank");
        }
        courseId = courseId == null ? "" : courseId;
        fileName = fileName == null ? "" : fileName;
        mediaType = mediaType == null ? "application/octet-stream" : mediaType;
    }
}

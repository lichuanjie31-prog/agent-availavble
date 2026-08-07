package com.youkeda.assistant.feature.learning.domain.material;

import java.util.Objects;

public record CourseMaterialIndexingState(
        String fileId, String courseId, String textId,
        int nextChunkIndex, int totalChunks) {
    public CourseMaterialIndexingState {
        fileId = Objects.requireNonNull(fileId, "fileId must not be null");
        courseId = Objects.requireNonNull(courseId, "courseId must not be null");
        textId = Objects.requireNonNull(textId, "textId must not be null");
        if (nextChunkIndex < 0) throw new IllegalArgumentException("nextChunkIndex must not be negative");
        if (totalChunks < 0 || nextChunkIndex > totalChunks)
            throw new IllegalArgumentException("invalid chunk progress");
    }
}

package com.youkeda.assistant.feature.learning.domain.material.workflow;

import java.util.Map;
import java.util.Objects;

/**
 * 课程资料状态图的可持久化业务状态。
 */
public record CourseMaterialGraphState(
        String fileId,
        String courseId,
        String textId,
        int nextChunkIndex,
        int totalChunks,
        int retryCount,
        String message) {

    public CourseMaterialGraphState {
        fileId = Objects.requireNonNullElse(fileId, "");
        courseId = Objects.requireNonNullElse(courseId, "");
        textId = Objects.requireNonNullElse(textId, "");
        message = Objects.requireNonNullElse(message, "");
    }

    public static CourseMaterialGraphState from(Map<String, Object> attributes) {
        String fileId = attr(attributes, "fileId");
        String courseId = attr(attributes, "courseId");
        String textId = attr(attributes, "textId");
        int nextChunkIndex = intAttr(attributes, "nextChunkIndex");
        int totalChunks = intAttr(attributes, "totalChunks");
        int retryCount = intAttr(attributes, "retryCount");
        return new CourseMaterialGraphState(
                fileId, courseId, textId, nextChunkIndex, totalChunks, retryCount, "");
    }

    public CourseMaterialGraphState withTextId(String textId) {
        return new CourseMaterialGraphState(
                fileId, courseId, textId, nextChunkIndex, totalChunks, retryCount, message);
    }

    public CourseMaterialGraphState withNextChunk(int nextChunkIndex, int totalChunks) {
        return new CourseMaterialGraphState(
                fileId, courseId, textId, nextChunkIndex, totalChunks, retryCount, message);
    }

    public CourseMaterialGraphState withRetry(int retryCount) {
        return new CourseMaterialGraphState(
                fileId, courseId, textId, nextChunkIndex, totalChunks, retryCount, message);
    }

    public CourseMaterialGraphState withMessage(String message) {
        return new CourseMaterialGraphState(
                fileId, courseId, textId, nextChunkIndex, totalChunks, retryCount, message);
    }

    private static String attr(Map<String, Object> attrs, String key) {
        Object v = attrs.get(key);
        return v instanceof String s ? s : "";
    }

    private static int intAttr(Map<String, Object> attrs, String key) {
        Object v = attrs.get(key);
        if (v instanceof Number n) return n.intValue();
        if (v instanceof String s) {
            try { return Integer.parseInt(s); } catch (NumberFormatException e) { return 0; }
        }
        return 0;
    }
}

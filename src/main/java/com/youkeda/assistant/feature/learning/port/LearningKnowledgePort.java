package com.youkeda.assistant.feature.learning.port;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Learning-facing boundary around document persistence and RAG state. */
public interface LearningKnowledgePort {
    MaterialDocument storeCourseMaterial(
            String knowledgeBaseId, String courseId, String fileName, byte[] content);
    Optional<MaterialDocument> findById(String materialId);
    List<MaterialDocument> findByStatus(MaterialStatus status);
    void update(MaterialUpdate update);

    enum MaterialStatus { PROCESSING, READY, FAILED }

    record MaterialDocument(
            String id, String knowledgeBaseId, String courseId, String fileName,
            long sizeBytes, MaterialStatus status, String processingStep,
            int retryCount, String textId, int nextChunkIndex, int totalChunks, int chunkCount,
            String errorMessage, Instant createdAt, Instant updatedAt) {}

    record MaterialUpdate(
            String id, MaterialStatus status, String processingStep,
            int retryCount, String textId, int nextChunkIndex,
            int totalChunks, int chunkCount, String errorMessage, Instant updatedAt) {}
}

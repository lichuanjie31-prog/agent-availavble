package com.youkeda.assistant.platform.knowledge.rag.model;

import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeDocumentStatus;

import java.time.Instant;

/** 返回给管理页面的文档处理状态和索引统计。 */
public record KnowledgeDocumentResponse(
        String id,
        String knowledgeBaseId,
        String fileName,
        long sizeBytes,
        int chunkCount,
        KnowledgeDocumentStatus status,
        String errorMessage,
        Instant createdAt,
        Instant updatedAt) {
}

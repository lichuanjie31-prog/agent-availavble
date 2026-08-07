package com.youkeda.assistant.infrastructure.persistence.rag.vector;

/**
 * 向量检索返回的文档切片。
 *
 * @param score Qdrant 返回的相似度得分
 */
public record RetrievedChunk(
        String knowledgeBaseId,
        String documentId,
        String fileName,
        int chunkIndex,
        String content,
        double score) {
}

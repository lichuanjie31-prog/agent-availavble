package com.youkeda.assistant.infrastructure.persistence.rag.vector;

import java.util.List;

/**
 * 准备写入向量数据库的完整文档切片。
 *
 * @param vector 与配置维度一致的文本向量
 */
public record VectorChunk(
        String id,
        String accountId,
        String knowledgeBaseId,
        String documentId,
        String fileName,
        int chunkIndex,
        String content,
        List<Double> vector) {
}

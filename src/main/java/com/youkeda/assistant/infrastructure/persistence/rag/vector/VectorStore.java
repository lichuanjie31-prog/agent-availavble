package com.youkeda.assistant.infrastructure.persistence.rag.vector;

import java.util.List;

/** RAG 模块使用的向量存储抽象，隔离具体数据库实现。 */
public interface VectorStore {
    /** 批量新增或覆盖文档切片。 */
    void upsert(List<VectorChunk> chunks);

    /** 按微信账号和可选知识库范围执行相似度检索。 */
    List<RetrievedChunk> search(String accountId, String knowledgeBaseId,
                                List<Double> queryVector, int limit);

    /** 按微信账号、知识库和可选指定文档执行相似度检索。 */
    default List<RetrievedChunk> search(String accountId, String knowledgeBaseId,
                                        String documentId, List<Double> queryVector, int limit) {
        return search(accountId, knowledgeBaseId, queryVector, limit);
    }

    /** 删除指定文档的全部向量切片。 */
    void deleteDocument(String documentId);

    /** 删除指定知识库的全部向量切片。 */
    void deleteKnowledgeBase(String knowledgeBaseId);
}

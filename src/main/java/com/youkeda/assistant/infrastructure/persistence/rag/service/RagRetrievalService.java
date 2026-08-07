package com.youkeda.assistant.infrastructure.persistence.rag.service;

import com.youkeda.assistant.infrastructure.persistence.rag.config.RagProperties;
import com.youkeda.assistant.platform.model.EmbeddingModelPort;
import com.youkeda.assistant.infrastructure.persistence.rag.vector.RetrievedChunk;
import com.youkeda.assistant.infrastructure.persistence.rag.vector.VectorStore;
import org.springframework.stereotype.Service;

import java.util.List;

/** 负责查询参数校验、查询向量生成和向量数据库检索。 */
@Service
public class RagRetrievalService {
    private final RagProperties properties;
    private final EmbeddingModelPort embeddingClient;
    private final VectorStore vectorStore;
    private final HybridRagRanker ranker;

    public RagRetrievalService(RagProperties properties,
                               EmbeddingModelPort embeddingClient,
                               VectorStore vectorStore,
                               HybridRagRanker ranker) {
        this.properties = properties;
        this.embeddingClient = embeddingClient;
        this.vectorStore = vectorStore;
        this.ranker = ranker;
    }

    /**
     * 在指定微信账号范围内检索相关文档切片。
     *
     * @param knowledgeBaseId 可为空，为空时搜索该账号下的全部知识库
     */
    public List<RetrievedChunk> search(String accountId, String knowledgeBaseId,
                                       String query, Integer limit) {
        return search(accountId, knowledgeBaseId, null, query, limit);
    }

    /** 在指定文档内执行检索，documentId 为空时覆盖该知识库的全部文档。 */
    public List<RetrievedChunk> search(String accountId, String knowledgeBaseId, String documentId,
                                       String query, Integer limit) {
        properties.requireEnabled();
        if (accountId == null || accountId.isBlank()) throw new IllegalArgumentException("缺少账号 ID");
        if (query == null || query.isBlank()) throw new IllegalArgumentException("检索问题不能为空");
        int actualLimit = limit == null ? properties.getDefaultTopK()
                : Math.max(1, Math.min(limit, 20));
        int candidateLimit = Math.max(actualLimit, Math.min(20, properties.getCandidateTopK()));
        List<RetrievedChunk> candidates = vectorStore.search(accountId, knowledgeBaseId, documentId,
                embeddingClient.embedQuery(query.trim()), candidateLimit);
        return ranker.rank(query, candidates, actualLimit).stream()
                .filter(chunk -> chunk.score() >= properties.getMinScore()).toList();
    }
}

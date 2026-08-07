package com.youkeda.assistant.infrastructure.persistence.rag.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * RAG 模块的集中配置。
 *
 * <p>配置项统一使用 {@code agent.rag} 前缀，并允许通过
 * {@code application.properties} 中的环境变量占位符覆盖默认值。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "agent.rag")
public class RagProperties {
    /** 是否启用知识库上传、向量化和检索功能。 */
    private boolean enabled;

    /** Qdrant REST API 地址。 */
    private String qdrantUrl = "http://localhost:6333";

    /** Qdrant API 密钥。 */
    private String qdrantApiKey = "";

    /** 保存所有文档切片的 Qdrant Collection 名称。 */
    private String collection = "wechat_knowledge_chunks";

    /** 阿里向量模型的 OpenAI 兼容接口地址。 */
    private String embeddingBaseUrl = "";

    /** 阿里向量模型 API 密钥。 */
    private String embeddingApiKey = "";

    /** 文本向量模型名称。 */
    private String embeddingModel = "text-embedding-v4";

    /** 向量维度，必须与 Qdrant Collection 的维度保持一致。 */
    private int embeddingDimensions = 1024;

    /** 上传文件在本机的持久化目录。 */
    private String storageDir = ".data/knowledge-files";

    /** 单个上传文件允许的最大字节数。 */
    private long maxFileSize = 20L * 1024 * 1024;

    /** 单个文本切片的目标字符数。 */
    private int chunkSize = 1200;

    /** 相邻文本切片之间重复保留的字符数。 */
    private int chunkOverlap = 150;

    /** 未显式指定时返回的默认检索结果数。 */
    private int defaultTopK = 5;

    /** 最低可接受的向量相关度，低于该值的片段不会进入模型上下文。 */
    private double minScore = 0.55;

    /** 混合排序时保留的向量初召回候选数量。 */
    private int candidateTopK = 20;

    /**
     * 在执行需要外部服务的 RAG 操作前校验必要配置。
     *
     * @throws IllegalStateException RAG 未启用或向量模型配置不完整
     */
    public void requireEnabled() {
        if (!enabled) throw new IllegalStateException("RAG 尚未启用，请配置 RAG_ENABLED=true");
        if (embeddingApiKey == null || embeddingApiKey.isBlank()) {
            throw new IllegalStateException("缺少阿里向量模型 API Key");
        }
        if (embeddingBaseUrl == null || embeddingBaseUrl.isBlank()) {
            throw new IllegalStateException("缺少阿里向量模型 Base URL");
        }
    }
}

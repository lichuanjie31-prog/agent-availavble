package com.youkeda.assistant.platform.knowledge.rag.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/**
 * 知识库文档元数据。
 *
 * <p>原始文件保存在本地文件系统，文档切片和向量保存在 Qdrant。</p>
 */
@Entity
@Table(name = "knowledge_document", indexes =
        @Index(name = "idx_knowledge_document_base", columnList = "knowledgeBaseId,status"))
@Getter
@Setter
public class KnowledgeDocument {
    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false, length = 36)
    private String knowledgeBaseId;

    /** 课程学习场景中的课程标识，普通知识库文档可以为空。 */
    @Column(length = 128)
    private String courseId;

    @Column(nullable = false, length = 255)
    private String originalFileName;

    /** 原始文件在本机的安全规范化路径。 */
    @Column(nullable = false, length = 512)
    private String storedPath;

    private long sizeBytes;
    private int chunkCount;

    /** 课程资料处理的可恢复节点。 */
    @Column(length = 40)
    private String processingStep;

    private int retryCount;

    @Column(length = 64)
    private String textId;

    private int nextChunkIndex;
    private int totalChunks;

    @Lob
    @Column(columnDefinition = "LONGTEXT")
    private String extractedText;

    /** 后台索引任务的当前状态。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private KnowledgeDocumentStatus status;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String errorMessage;

    private Instant createdAt;
    private Instant updatedAt;
}

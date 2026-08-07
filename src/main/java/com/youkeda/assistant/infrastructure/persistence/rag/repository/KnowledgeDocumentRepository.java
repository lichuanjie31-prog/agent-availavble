package com.youkeda.assistant.infrastructure.persistence.rag.repository;

import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeDocument;
import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeDocumentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** 知识库文档元数据的 JPA 数据访问接口。 */
public interface KnowledgeDocumentRepository extends JpaRepository<KnowledgeDocument, String> {
    /** 查询知识库中的文档，最新上传的文档排在前面。 */
    List<KnowledgeDocument> findByKnowledgeBaseIdOrderByCreatedAtDesc(String knowledgeBaseId);

    /** 查询指定处理状态的文档，用于启动时恢复未完成任务。 */
    List<KnowledgeDocument> findByStatus(KnowledgeDocumentStatus status);

    /** 删除一个知识库下的全部文档元数据。 */
    long deleteByKnowledgeBaseId(String knowledgeBaseId);
}

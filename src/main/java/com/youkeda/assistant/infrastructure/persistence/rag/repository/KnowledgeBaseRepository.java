package com.youkeda.assistant.infrastructure.persistence.rag.repository;

import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeBase;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** 知识库元数据的 JPA 数据访问接口。 */
public interface KnowledgeBaseRepository extends JpaRepository<KnowledgeBase, String> {
    /** 按创建顺序查询指定微信账号的全部知识库。 */
    List<KnowledgeBase> findByAccountIdOrderByCreatedAtAsc(String accountId);
}

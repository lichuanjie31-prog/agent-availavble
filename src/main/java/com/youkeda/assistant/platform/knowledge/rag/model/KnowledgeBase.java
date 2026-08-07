package com.youkeda.assistant.platform.knowledge.rag.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/** 表示一个绑定到微信 Bot 账号的知识库。 */
@Entity
@Table(name = "knowledge_base", indexes =
        @Index(name = "idx_knowledge_base_account", columnList = "accountId"))
@Getter
@Setter
public class KnowledgeBase {
    @Id
    @Column(length = 36)
    private String id;

    /** 接收消息并使用该知识库的本地微信账号 ID。 */
    @Column(nullable = false, length = 36)
    private String accountId;

    @Column(nullable = false, length = 128)
    private String name;

    private Instant createdAt;
    private Instant updatedAt;
}

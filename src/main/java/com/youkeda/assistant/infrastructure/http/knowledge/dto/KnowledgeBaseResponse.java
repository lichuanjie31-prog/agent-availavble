package com.youkeda.assistant.infrastructure.http.knowledge.dto;

import java.time.Instant;

/** 返回给管理页面的知识库摘要信息。 */
public record KnowledgeBaseResponse(
        String id,
        String accountId,
        String name,
        long documentCount,
        Instant createdAt,
        Instant updatedAt) {
}

package com.youkeda.assistant.infrastructure.http.knowledge.dto;

/** 创建知识库接口的请求参数。 */
public record CreateKnowledgeBaseRequest(String accountId, String name) {
}

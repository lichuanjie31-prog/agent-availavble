package com.youkeda.assistant.infrastructure.http.knowledge.dto;

/** 管理页面测试向量检索时提交的查询参数。 */
public record KnowledgeSearchRequest(String query, Integer limit) {
}

package com.youkeda.assistant.platform.knowledge.rag.model;

/** 文档从上传到完成向量索引的生命周期状态。 */
public enum KnowledgeDocumentStatus {
    /** 文件已经保存，后台正在解析或生成向量。 */
    PROCESSING,
    /** 文档向量索引已完成，可以参与检索。 */
    READY,
    /** 解析、向量化或写入 Qdrant 过程中发生错误。 */
    FAILED
}

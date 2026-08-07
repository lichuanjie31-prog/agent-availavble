package com.youkeda.assistant.platform.model;

import java.util.List;

/** 将文档文本和查询文本转换为语义向量的抽象接口。 */
public interface EmbeddingModelPort {
    /** 批量生成文档切片向量，结果顺序与输入顺序一致。 */
    List<List<Double>> embedDocuments(List<String> texts);

    /** 生成单个检索问题的查询向量。 */
    List<Double> embedQuery(String text);
}

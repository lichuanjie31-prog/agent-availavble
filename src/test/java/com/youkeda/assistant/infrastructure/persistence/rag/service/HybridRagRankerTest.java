package com.youkeda.assistant.infrastructure.persistence.rag.service;

import com.youkeda.assistant.infrastructure.persistence.rag.vector.RetrievedChunk;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HybridRagRankerTest {
    private final HybridRagRanker ranker = new HybridRagRanker();

    @Test
    void promotesExactKeywordInDocumentContent() {
        RetrievedChunk semanticOnly = new RetrievedChunk("base", "one", "说明.docx", 0,
                "这是普通描述", 0.80);
        RetrievedChunk keywordMatch = new RetrievedChunk("base", "two", "名单.docx", 0,
                "作者：韩啸、李佳杭", 0.70);

        List<RetrievedChunk> ranked = ranker.rank("作者是谁", List.of(semanticOnly, keywordMatch), 2);

        assertEquals("two", ranked.getFirst().documentId());
    }
}

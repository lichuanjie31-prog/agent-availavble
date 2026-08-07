package com.youkeda.assistant.platform.knowledge.rag.document;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DocumentChunkerTest {
    @Test
    void splitsLongTextWithOverlapAndKeepsContent() {
        DocumentChunker chunker = new DocumentChunker(200, 30);
        String text = "第一段。".repeat(80);

        List<String> chunks = chunker.chunk(text);

        assertTrue(chunks.size() > 1);
        assertTrue(chunks.stream().allMatch(value -> value.length() <= 200));
        assertTrue(chunks.getFirst().startsWith("第一段"));
    }

    @Test
    void returnsEmptyListForBlankText() {
        DocumentChunker chunker = new DocumentChunker(1200, 150);

        assertEquals(List.of(), chunker.chunk("  \n  "));
        assertFalse(chunker.chunk("有效内容").isEmpty());
    }
}

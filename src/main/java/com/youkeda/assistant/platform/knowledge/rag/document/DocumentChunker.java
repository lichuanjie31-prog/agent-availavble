package com.youkeda.assistant.platform.knowledge.rag.document;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 将长文本切分为适合向量化的重叠片段。
 *
 * <p>优先在换行和句末标点处分段，重叠区域用于降低语义被切断造成的召回损失。</p>
 */
@Component
public class DocumentChunker {
    private final int chunkSize;
    private final int chunkOverlap;

    public DocumentChunker(
            @Value("${agent.rag.chunk-size:1200}") int chunkSize,
            @Value("${agent.rag.chunk-overlap:150}") int chunkOverlap) {
        this.chunkSize = Math.max(200, chunkSize);
        this.chunkOverlap = Math.min(Math.max(0, chunkOverlap), this.chunkSize / 2);
    }

    /** 根据配置的目标长度和重叠长度生成不可变切片列表。 */
    public List<String> chunk(String source) {
        if (source == null || source.isBlank()) return List.of();
        String text = source.replace("\r\n", "\n").replace('\r', '\n').trim();
        List<String> chunks = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int desiredEnd = Math.min(text.length(), start + chunkSize);
            int end = findBoundary(text, start, desiredEnd);
            String chunk = text.substring(start, end).trim();
            if (!chunk.isBlank()) chunks.add(chunk);
            if (end >= text.length()) break;
            start = Math.max(start + 1, end - chunkOverlap);
        }
        return List.copyOf(chunks);
    }

    /** 在目标结束位置之前寻找较自然的句子边界。 */
    private int findBoundary(String text, int start, int desiredEnd) {
        if (desiredEnd >= text.length()) return text.length();
        int minimum = start + Math.max(100, (desiredEnd - start) * 2 / 3);
        for (int index = desiredEnd; index >= minimum; index--) {
            char value = text.charAt(index - 1);
            if (value == '\n' || value == '。' || value == '！' || value == '？'
                    || value == '.' || value == '!' || value == '?') {
                return index;
            }
        }
        return desiredEnd;
    }
}

package com.youkeda.assistant.infrastructure.persistence.rag.service;

import com.youkeda.assistant.infrastructure.persistence.rag.vector.RetrievedChunk;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;
import org.springframework.stereotype.Component;

/** Combines vector similarity with lightweight filename and content keyword matching. */
@Component
public final class HybridRagRanker {
    public List<RetrievedChunk> rank(String query, List<RetrievedChunk> candidates, int limit) {
        String normalizedQuery = normalize(query);
        return candidates.stream().map(chunk -> new ScoredChunk(chunk,
                        chunk.score() * 0.75 + keywordScore(normalizedQuery, chunk) * 0.25))
                .sorted(Comparator.comparingDouble(ScoredChunk::score).reversed())
                .limit(limit).map(ScoredChunk::toRetrievedChunk).toList();
    }

    private static double keywordScore(String query, RetrievedChunk chunk) {
        if (query.length() < 2) return 0;
        String source = normalize(chunk.fileName() + " " + chunk.content());
        long matches = IntStream.range(0, query.length() - 1)
                .mapToObj(index -> query.substring(index, index + 2))
                .filter(source::contains).distinct().count();
        return Math.min(1.0, matches / (double) Math.max(1, query.length() - 1));
    }

    private static String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("[^\\p{IsHan}a-z0-9]", "");
    }

    private record ScoredChunk(RetrievedChunk chunk, double score) {
        private RetrievedChunk toRetrievedChunk() {
            return new RetrievedChunk(chunk.knowledgeBaseId(), chunk.documentId(), chunk.fileName(),
                    chunk.chunkIndex(), chunk.content(), score);
        }
    }
}

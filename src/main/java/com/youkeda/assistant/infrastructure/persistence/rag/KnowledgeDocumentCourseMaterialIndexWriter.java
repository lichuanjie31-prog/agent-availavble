package com.youkeda.assistant.infrastructure.persistence.rag;

import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialChunk;
import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialIndexTemporarilyUnavailableException;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialIndexWriter;
import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialStep;
import com.youkeda.assistant.infrastructure.persistence.rag.repository.KnowledgeBaseRepository;
import com.youkeda.assistant.infrastructure.persistence.rag.repository.KnowledgeDocumentRepository;
import com.youkeda.assistant.infrastructure.persistence.rag.vector.VectorChunk;
import com.youkeda.assistant.infrastructure.persistence.rag.vector.VectorStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
@ConditionalOnProperty(
        prefix = "agent.loop.course-learning",
        name = "enabled",
        havingValue = "true"
)
public final class KnowledgeDocumentCourseMaterialIndexWriter
        implements CourseMaterialIndexWriter {

    private final KnowledgeDocumentRepository documentRepository;
    private final KnowledgeBaseRepository baseRepository;
    private final VectorStore vectorStore;

    public KnowledgeDocumentCourseMaterialIndexWriter(
            KnowledgeDocumentRepository documentRepository,
            KnowledgeBaseRepository baseRepository,
            VectorStore vectorStore) {
        this.documentRepository = documentRepository;
        this.baseRepository = baseRepository;
        this.vectorStore = vectorStore;
    }

    @Override
    public boolean contains(String chunkId) {
        int separator = chunkId.lastIndexOf(':');
        if (separator < 1) return false;
        String documentId = chunkId.substring(0, separator);
        int chunkIndex = Integer.parseInt(chunkId.substring(separator + 1));
        return documentRepository.findById(documentId)
                .map(value -> value.getNextChunkIndex() > chunkIndex)
                .orElse(false);
    }

    @Override
    public void upsert(String courseId, String fileId,
                        CourseMaterialChunk chunk, List<Double> vector) {
        try {
            var document = documentRepository.findById(fileId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "课程资料不存在: " + fileId));
            var base = baseRepository.findById(document.getKnowledgeBaseId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "知识库不存在: " + document.getKnowledgeBaseId()));
            String vectorId = UUID.nameUUIDFromBytes(
                    chunk.id().getBytes(StandardCharsets.UTF_8)).toString();
            vectorStore.upsert(List.of(new VectorChunk(
                    vectorId, base.getAccountId(), base.getId(),
                    document.getId(), document.getOriginalFileName(),
                    chunk.index(), chunk.content(), vector)));
            document.setNextChunkIndex(chunk.index() + 1);
            document.setProcessingStep(CourseMaterialStep.INDEXING.name());
            document.setUpdatedAt(Instant.now());
            documentRepository.save(document);
        } catch (RuntimeException e) {
            throw new CourseMaterialIndexTemporarilyUnavailableException(e.getMessage());
        }
    }
}

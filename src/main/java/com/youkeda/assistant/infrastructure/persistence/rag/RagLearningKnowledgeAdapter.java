package com.youkeda.assistant.infrastructure.persistence.rag;

import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeDocument;
import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeDocumentStatus;
import com.youkeda.assistant.infrastructure.persistence.rag.repository.KnowledgeDocumentRepository;
import com.youkeda.assistant.infrastructure.persistence.rag.service.KnowledgeDocumentService;
import com.youkeda.assistant.feature.learning.port.LearningKnowledgePort;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/** RAG persistence adapter exposed through the learning-owned port. */
@Component
public final class RagLearningKnowledgeAdapter implements LearningKnowledgePort {
    private final KnowledgeDocumentService documents;
    private final KnowledgeDocumentRepository repository;

    public RagLearningKnowledgeAdapter(KnowledgeDocumentService documents,
                                       KnowledgeDocumentRepository repository) {
        this.documents = documents;
        this.repository = repository;
    }

    @Override
    public MaterialDocument storeCourseMaterial(String knowledgeBaseId, String courseId,
                                                String fileName, byte[] content) {
        var stored = documents.storeCourseMaterial(
                knowledgeBaseId, courseId, fileName, content);
        return repository.findById(stored.id()).map(this::map)
                .orElseThrow(() -> new IllegalStateException("Stored material is missing"));
    }

    @Override
    public Optional<MaterialDocument> findById(String materialId) {
        return repository.findById(materialId).map(this::map);
    }

    @Override
    public List<MaterialDocument> findByStatus(MaterialStatus status) {
        return repository.findByStatus(toPersistence(status)).stream().map(this::map).toList();
    }

    @Override
    public void update(MaterialUpdate update) {
        KnowledgeDocument document = repository.findById(update.id())
                .orElseThrow(() -> new IllegalArgumentException("Unknown material: " + update.id()));
        document.setStatus(toPersistence(update.status()));
        document.setProcessingStep(update.processingStep());
        document.setRetryCount(update.retryCount());
        document.setTextId(update.textId());
        document.setNextChunkIndex(update.nextChunkIndex());
        document.setTotalChunks(update.totalChunks());
        document.setChunkCount(update.chunkCount());
        document.setErrorMessage(update.errorMessage());
        document.setUpdatedAt(update.updatedAt());
        repository.save(document);
    }

    private MaterialDocument map(KnowledgeDocument value) {
        return new MaterialDocument(value.getId(), value.getKnowledgeBaseId(),
                value.getCourseId(), value.getOriginalFileName(), value.getSizeBytes(),
                fromPersistence(value.getStatus()), value.getProcessingStep(),
                value.getRetryCount(), value.getTextId(), value.getNextChunkIndex(),
                value.getTotalChunks(), value.getChunkCount(), value.getErrorMessage(), value.getCreatedAt(),
                value.getUpdatedAt());
    }

    private static KnowledgeDocumentStatus toPersistence(MaterialStatus status) {
        return KnowledgeDocumentStatus.valueOf(status.name());
    }

    private static MaterialStatus fromPersistence(KnowledgeDocumentStatus status) {
        return MaterialStatus.valueOf(status.name());
    }
}

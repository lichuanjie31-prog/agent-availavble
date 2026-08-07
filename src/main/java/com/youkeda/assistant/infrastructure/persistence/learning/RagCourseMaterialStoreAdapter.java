package com.youkeda.assistant.infrastructure.persistence.learning;

import com.youkeda.assistant.infrastructure.persistence.rag.repository.KnowledgeDocumentRepository;
import com.youkeda.assistant.feature.learning.domain.CourseMaterialReference;
import com.youkeda.assistant.feature.learning.port.CourseMaterialStore;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;

/** Material metadata adapter backed by the existing knowledge_document table. */
@Component
public final class RagCourseMaterialStoreAdapter implements CourseMaterialStore {
    private final KnowledgeDocumentRepository repository;

    public RagCourseMaterialStoreAdapter(KnowledgeDocumentRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<CourseMaterialReference> findById(String materialId) {
        return repository.findById(materialId).map(value -> new CourseMaterialReference(
                value.getId(), value.getCourseId(), value.getOriginalFileName(),
                "application/octet-stream"));
    }

    @Override
    public void updateProcessingState(String materialId, String state) {
        var document = repository.findById(materialId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown material: " + materialId));
        document.setProcessingStep(state);
        document.setUpdatedAt(Instant.now());
        repository.save(document);
    }

    @Override
    public void attachExtractedText(String materialId, String textReference) {
        var document = repository.findById(materialId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown material: " + materialId));
        document.setTextId(textReference);
        document.setUpdatedAt(Instant.now());
        repository.save(document);
    }
}

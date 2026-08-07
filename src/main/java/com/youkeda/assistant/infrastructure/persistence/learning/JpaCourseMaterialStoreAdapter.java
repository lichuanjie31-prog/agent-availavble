package com.youkeda.assistant.infrastructure.persistence.learning;

import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeDocument;
import com.youkeda.assistant.infrastructure.persistence.rag.repository.KnowledgeDocumentRepository;
import com.youkeda.assistant.feature.learning.domain.CourseMaterialReference;
import com.youkeda.assistant.feature.learning.port.CourseMaterialStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;

/**
 * Adapter that bridges {@link CourseMaterialStore} to the existing
 * {@link KnowledgeDocumentRepository} until material persistence is fully migrated.
 */
@Component
@ConditionalOnProperty(prefix = "agent.loop.course-learning", name = "enabled",
        havingValue = "true")
public final class JpaCourseMaterialStoreAdapter implements CourseMaterialStore {
    private final KnowledgeDocumentRepository repository;

    public JpaCourseMaterialStoreAdapter(KnowledgeDocumentRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<CourseMaterialReference> findById(String materialId) {
        return repository.findById(materialId).map(doc -> new CourseMaterialReference(
                doc.getId(), doc.getCourseId() == null ? "" : doc.getCourseId(),
                doc.getOriginalFileName(), "application/octet-stream"));
    }

    @Override
    public void updateProcessingState(String materialId, String state) {
        KnowledgeDocument doc = repository.findById(materialId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unknown material: " + materialId));
        doc.setProcessingStep(state);
        doc.setUpdatedAt(Instant.now());
        repository.save(doc);
    }

    @Override
    public void attachExtractedText(String materialId, String textReference) {
        KnowledgeDocument doc = repository.findById(materialId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unknown material: " + materialId));
        doc.setTextId(textReference);
        doc.setUpdatedAt(Instant.now());
        repository.save(doc);
    }
}

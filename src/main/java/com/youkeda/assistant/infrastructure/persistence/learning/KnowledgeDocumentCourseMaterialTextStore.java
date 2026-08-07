package com.youkeda.assistant.infrastructure.persistence.learning;

import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialStep;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialTextStore;
import com.youkeda.assistant.infrastructure.persistence.rag.repository.KnowledgeDocumentRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;

@Component
@ConditionalOnProperty(
        prefix = "agent.loop.course-learning",
        name = "enabled",
        havingValue = "true"
)
public final class KnowledgeDocumentCourseMaterialTextStore
        implements CourseMaterialTextStore {

    private final KnowledgeDocumentRepository repository;

    public KnowledgeDocumentCourseMaterialTextStore(
            KnowledgeDocumentRepository repository) {
        this.repository = repository;
    }

    @Override
    public String save(String fileId, String courseId, String text) {
        var document = repository.findById(fileId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "课程资料不存在: " + fileId));
        document.setCourseId(courseId);
        document.setTextId(fileId);
        document.setExtractedText(text);
        document.setProcessingStep(CourseMaterialStep.INDEXING.name());
        document.setUpdatedAt(Instant.now());
        repository.save(document);
        return fileId;
    }

    @Override
    public Optional<String> findById(String textId) {
        return repository.findById(textId)
                .map(value -> value.getExtractedText())
                .filter(value -> value != null && !value.isBlank());
    }
}

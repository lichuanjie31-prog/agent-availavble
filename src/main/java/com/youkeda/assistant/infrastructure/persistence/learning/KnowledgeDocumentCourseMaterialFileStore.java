package com.youkeda.assistant.infrastructure.persistence.learning;

import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialFile;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialFileStore;
import com.youkeda.assistant.infrastructure.persistence.rag.repository.KnowledgeDocumentRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

@Component
@ConditionalOnProperty(
        prefix = "agent.loop.course-learning",
        name = "enabled",
        havingValue = "true"
)
public final class KnowledgeDocumentCourseMaterialFileStore
        implements CourseMaterialFileStore {

    private final KnowledgeDocumentRepository repository;

    public KnowledgeDocumentCourseMaterialFileStore(
            KnowledgeDocumentRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<CourseMaterialFile> findById(String fileId) {
        return repository.findById(fileId).map(document -> {
            try {
                return new CourseMaterialFile(
                        document.getId(),
                        document.getOriginalFileName(),
                        Files.readAllBytes(Path.of(document.getStoredPath())));
            } catch (Exception e) {
                throw new IllegalStateException(
                        "无法读取课程资料文件: " + fileId, e);
            }
        });
    }
}

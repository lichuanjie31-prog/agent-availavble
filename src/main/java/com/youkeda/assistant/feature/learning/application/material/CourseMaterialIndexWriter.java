package com.youkeda.assistant.feature.learning.application.material;


import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialChunk;
import java.util.List;

/**
 * @deprecated since phase 3 — index writing is being consolidated into
 * {@link com.youkeda.assistant.feature.learning.port.LearningKnowledgePort}.
 * Implementation moved to {@code infrastructure.persistence.rag}.
 */
@Deprecated
public interface CourseMaterialIndexWriter {

    boolean contains(String chunkId);

    void upsert(String courseId, String fileId,
                CourseMaterialChunk chunk, List<Double> vector);
}

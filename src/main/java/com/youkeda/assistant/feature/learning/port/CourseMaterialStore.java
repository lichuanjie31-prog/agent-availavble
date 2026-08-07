package com.youkeda.assistant.feature.learning.port;

import com.youkeda.assistant.feature.learning.domain.CourseMaterialReference;

import java.util.Optional;

/** Stores material metadata and content references outside domain state. */
public interface CourseMaterialStore {
    Optional<CourseMaterialReference> findById(String materialId);
    void updateProcessingState(String materialId, String state);
    void attachExtractedText(String materialId, String textReference);
}

package com.youkeda.assistant.feature.learning.application.material;


import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialFile;
import java.util.Optional;

/**
 * @deprecated since phase 3 — file storage is being consolidated into
 * {@link com.youkeda.assistant.feature.learning.port.CourseMaterialStore}.
 * Implementation moved to {@code infrastructure.persistence.learning}.
 */
@Deprecated
public interface CourseMaterialFileStore {

    Optional<CourseMaterialFile> findById(String fileId);
}
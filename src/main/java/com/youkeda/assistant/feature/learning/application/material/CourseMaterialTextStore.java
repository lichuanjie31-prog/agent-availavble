package com.youkeda.assistant.feature.learning.application.material;


import java.util.Optional;

/**
 * @deprecated since phase 3 — text storage is being consolidated into
 * {@link com.youkeda.assistant.feature.learning.port.CourseMaterialStore}.
 * Implementation moved to {@code infrastructure.persistence.learning}.
 */
@Deprecated
public interface CourseMaterialTextStore {

    String save(String fileId, String courseId, String text);

    Optional<String> findById(String textId);
}
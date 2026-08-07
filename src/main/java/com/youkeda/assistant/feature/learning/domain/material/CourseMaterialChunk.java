package com.youkeda.assistant.feature.learning.domain.material;

import java.util.Objects;

public record CourseMaterialChunk(String id, String textId, int index, String content) {
    public CourseMaterialChunk {
        id = Objects.requireNonNull(id, "id must not be null");
        textId = Objects.requireNonNull(textId, "textId must not be null");
        content = Objects.requireNonNull(content, "content must not be null");
        if (index < 0) throw new IllegalArgumentException("index must not be negative");
        if (content.isBlank()) throw new IllegalArgumentException("content must not be blank");
    }
}

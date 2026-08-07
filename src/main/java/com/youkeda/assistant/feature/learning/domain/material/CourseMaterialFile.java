package com.youkeda.assistant.feature.learning.domain.material;

import java.util.Arrays;
import java.util.Objects;

public record CourseMaterialFile(String fileId, String fileName, byte[] content) {
    public CourseMaterialFile {
        fileId = Objects.requireNonNull(fileId, "fileId must not be null");
        fileName = Objects.requireNonNull(fileName, "fileName must not be null");
        content = Objects.requireNonNull(content, "content must not be null");
        content = Arrays.copyOf(content, content.length);
    }

    @Override
    public byte[] content() {
        return Arrays.copyOf(content, content.length);
    }
}

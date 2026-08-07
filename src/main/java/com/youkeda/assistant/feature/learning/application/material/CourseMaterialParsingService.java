package com.youkeda.assistant.feature.learning.application.material;


import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialFile;
import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialParseResult;
import com.youkeda.assistant.platform.knowledge.rag.DocumentParserPort;

import java.util.Objects;

public final class CourseMaterialParsingService {

    private final CourseMaterialFileStore fileStore;
    private final DocumentParserPort fileParseService;

    public CourseMaterialParsingService(
            CourseMaterialFileStore fileStore,
            DocumentParserPort fileParseService
    ) {
        this.fileStore = Objects.requireNonNull(fileStore);
        this.fileParseService =
                Objects.requireNonNull(fileParseService);
    }

    public CourseMaterialParseResult parse(String fileId) {
        var storedFile = fileStore.findById(fileId);

        if (storedFile.isEmpty()) {
            return CourseMaterialParseResult.fileNotFound();
        }

        CourseMaterialFile file = storedFile.get();

        String text = fileParseService.extractText(
                file.fileName(),
                file.content()
        );

        if (text == null || text.isBlank()) {
            return CourseMaterialParseResult.textEmpty();
        }

        return CourseMaterialParseResult.extracted(text);
    }
}
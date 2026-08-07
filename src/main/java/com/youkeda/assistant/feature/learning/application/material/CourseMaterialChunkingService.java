package com.youkeda.assistant.feature.learning.application.material;


import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialChunk;
import com.youkeda.assistant.platform.knowledge.rag.document.DocumentChunker;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class CourseMaterialChunkingService {

    private final CourseMaterialTextStore textStore;
    private final DocumentChunker documentChunker;

    public CourseMaterialChunkingService(
            CourseMaterialTextStore textStore,
            DocumentChunker documentChunker
    ) {
        this.textStore = Objects.requireNonNull(textStore);
        this.documentChunker =
                Objects.requireNonNull(documentChunker);
    }

    public List<CourseMaterialChunk> chunk(
            String textId
    ) {
        String text = textStore
                .findById(textId)
                .orElseThrow(
                        () -> new IllegalArgumentException(
                                "Parsed text not found: " + textId
                        )
                );

        List<String> contents =
                documentChunker.chunk(text);

        if (contents.isEmpty()) {
            throw new IllegalArgumentException(
                    "Parsed text contains no usable content"
            );
        }

        List<CourseMaterialChunk> chunks =
                new ArrayList<>(contents.size());

        for (int index = 0;
             index < contents.size();
             index++) {

            chunks.add(
                    new CourseMaterialChunk(
                            textId + ":" + index,
                            textId,
                            index,
                            contents.get(index)
                    )
            );
        }

        return List.copyOf(chunks);
    }
}
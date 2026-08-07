package com.youkeda.assistant.feature.learning.application.material;


import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialChunk;
import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialIndexingResult;
import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialIndexingState;
import com.youkeda.assistant.platform.model.EmbeddingModelPort;

import java.util.List;
import java.util.Objects;

/**
 * 按稳定分块 ID 逐块写入索引，并返回可恢复的下一个分块位置。
 */
public final class CourseMaterialIndexingService {

    private final CourseMaterialChunkingService chunkingService;
    private final EmbeddingModelPort embeddingClient;
    private final CourseMaterialIndexWriter indexWriter;

    public CourseMaterialIndexingService(
            CourseMaterialChunkingService chunkingService,
            EmbeddingModelPort embeddingClient,
            CourseMaterialIndexWriter indexWriter
    ) {
        this.chunkingService = Objects.requireNonNull(chunkingService);
        this.embeddingClient = Objects.requireNonNull(embeddingClient);
        this.indexWriter = Objects.requireNonNull(indexWriter);
    }

    public CourseMaterialIndexingResult execute(
            String fileId,
            String courseId,
            String textId,
            int nextChunkIndex
    ) {
        List<CourseMaterialChunk> chunks =
                chunkingService.chunk(textId);

        if (nextChunkIndex < 0 || nextChunkIndex > chunks.size()) {
            throw new IllegalArgumentException("invalid nextChunkIndex");
        }

        for (int index = nextChunkIndex;
             index < chunks.size();
             index++) {
            CourseMaterialChunk chunk = chunks.get(index);
            try {
                if (!indexWriter.contains(chunk.id())) {
                    List<List<Double>> vectors =
                            embeddingClient.embedDocuments(
                                    List.of(chunk.content())
                            );
                    if (vectors.size() != 1) {
                        throw new IllegalStateException(
                                "向量服务返回数量不正确"
                        );
                    }
                    indexWriter.upsert(
                            courseId,
                            fileId,
                            chunk,
                            vectors.getFirst()
                    );
                }
            } catch (RuntimeException e) {
                return CourseMaterialIndexingResult.paused(
                        new CourseMaterialIndexingState(
                                fileId,
                                courseId,
                                textId,
                                index,
                                chunks.size()
                        ),
                        "向量服务暂时不可用，稍后继续。"
                );
            }
        }

        return CourseMaterialIndexingResult.completed(
                new CourseMaterialIndexingState(
                        fileId,
                        courseId,
                        textId,
                        chunks.size(),
                        chunks.size()
                )
        );
    }
}

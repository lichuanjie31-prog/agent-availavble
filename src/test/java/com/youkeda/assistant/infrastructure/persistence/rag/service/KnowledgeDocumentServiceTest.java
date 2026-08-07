package com.youkeda.assistant.infrastructure.persistence.rag.service;

import com.youkeda.assistant.infrastructure.persistence.rag.config.RagProperties;
import com.youkeda.assistant.platform.knowledge.rag.document.DocumentChunker;
import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeDocumentResponse;
import com.youkeda.assistant.platform.model.EmbeddingModelPort;
import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeBase;
import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeDocument;
import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeDocumentStatus;
import com.youkeda.assistant.infrastructure.persistence.rag.repository.KnowledgeBaseRepository;
import com.youkeda.assistant.infrastructure.persistence.rag.repository.KnowledgeDocumentRepository;
import com.youkeda.assistant.infrastructure.persistence.rag.vector.VectorChunk;
import com.youkeda.assistant.infrastructure.persistence.rag.vector.VectorStore;
import com.youkeda.assistant.platform.knowledge.rag.DocumentParserPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KnowledgeDocumentServiceTest {
    @TempDir
    Path tempDir;

    @Test
    void uploadsParsesEmbedsAndStoresDocument() {
        RagProperties properties = new RagProperties();
        properties.setEnabled(true);
        properties.setEmbeddingApiKey("test-key");
        properties.setEmbeddingBaseUrl("https://example.com/v1");
        properties.setEmbeddingDimensions(3);
        properties.setStorageDir(tempDir.toString());
        KnowledgeBaseRepository bases = mock(KnowledgeBaseRepository.class);
        KnowledgeDocumentRepository documents = mock(KnowledgeDocumentRepository.class);
        DocumentParserPort parser = mock(DocumentParserPort.class);
        EmbeddingModelPort embeddings = mock(EmbeddingModelPort.class);
        VectorStore vectors = mock(VectorStore.class);
        KnowledgeBase base = new KnowledgeBase();
        base.setId("base-1");
        base.setAccountId("account-1");
        when(bases.findById("base-1")).thenReturn(Optional.of(base));
        AtomicReference<KnowledgeDocument> savedDocument = new AtomicReference<>();
        when(documents.save(any(KnowledgeDocument.class))).thenAnswer(invocation -> {
            KnowledgeDocument saved = invocation.getArgument(0);
            savedDocument.set(saved);
            return saved;
        });
        when(documents.findById(any(String.class)))
                .thenAnswer(invocation -> Optional.ofNullable(savedDocument.get()));
        when(parser.extractText(org.mockito.ArgumentMatchers.eq("manual.txt"),
                any(byte[].class))).thenReturn("hello world");
        when(embeddings.embedDocuments(List.of("hello world")))
                .thenReturn(List.of(List.of(0.1, 0.2, 0.3)));
        Executor directExecutor = Runnable::run;
        KnowledgeDocumentService service = new KnowledgeDocumentService(properties, bases,
                documents, parser, new DocumentChunker(
                        properties.getChunkSize(), properties.getChunkOverlap()), embeddings, vectors,
                directExecutor);

        KnowledgeDocumentResponse response = service.upload("base-1",
                new MockMultipartFile("file", "manual.txt", "text/plain", "hello".getBytes()));

        assertEquals(KnowledgeDocumentStatus.READY, response.status());
        assertEquals(1, response.chunkCount());
        assertTrue(Path.of(response.id()).getFileName().toString().length() > 0);
        ArgumentCaptor<List<VectorChunk>> captor = ArgumentCaptor.forClass(List.class);
        verify(vectors).upsert(captor.capture());
        assertEquals("account-1", captor.getValue().getFirst().accountId());
        assertEquals("hello world", captor.getValue().getFirst().content());
    }
}

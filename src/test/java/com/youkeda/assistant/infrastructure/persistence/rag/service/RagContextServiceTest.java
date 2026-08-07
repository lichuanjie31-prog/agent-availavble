package com.youkeda.assistant.infrastructure.persistence.rag.service;

import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeBase;
import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeDocument;
import com.youkeda.assistant.platform.knowledge.rag.model.KnowledgeDocumentStatus;
import com.youkeda.assistant.infrastructure.persistence.rag.repository.KnowledgeBaseRepository;
import com.youkeda.assistant.infrastructure.persistence.rag.repository.KnowledgeDocumentRepository;
import com.youkeda.assistant.infrastructure.persistence.rag.vector.RetrievedChunk;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RagContextServiceTest {
    private KnowledgeBaseRepository bases;
    private KnowledgeDocumentRepository documents;
    private RagRetrievalService retrieval;
    private RecentKnowledgeDocumentContext recentDocuments;
    private RagContextService service;

    @BeforeEach
    void setUp() {
        bases = mock(KnowledgeBaseRepository.class);
        documents = mock(KnowledgeDocumentRepository.class);
        retrieval = mock(RagRetrievalService.class);
        recentDocuments = mock(RecentKnowledgeDocumentContext.class);
        service = new RagContextService(bases, documents, retrieval, recentDocuments);
    }

    @Test
    void retrievesWhenQuestionContainsDocumentTitle() {
        KnowledgeBase base = base("base-1", "account-1");
        KnowledgeDocument document = document("专业规划.pdf", KnowledgeDocumentStatus.READY);
        when(bases.findByAccountIdOrderByCreatedAtAsc("account-1")).thenReturn(List.of(base));
        when(documents.findByKnowledgeBaseIdOrderByCreatedAtDesc("base-1"))
                .thenReturn(List.of(document));
        document.setId("doc-1");
        when(retrieval.search("account-1", "base-1", "doc-1", "专业规划里面常见问题是什么", 5))
                .thenReturn(List.of(new RetrievedChunk("base-1", "doc-1", "专业规划.pdf",
                        1, "常见问题：学习计划的确定", 0.88)));

        String context = service.retrieve("account-1",
                "专业规划里面常见问题是什么", false);

        assertTrue(context.contains("常见问题：学习计划的确定"));
        assertTrue(context.contains("专业规划.pdf"));
        assertTrue(RagContextService.isNamedDocumentContext(context));
    }

    @Test
    void skipsOrdinaryChatWithoutDocumentContext() {
        KnowledgeBase base = base("base-1", "account-1");
        when(bases.findByAccountIdOrderByCreatedAtAsc("account-1")).thenReturn(List.of(base));
        when(documents.findByKnowledgeBaseIdOrderByCreatedAtDesc("base-1"))
                .thenReturn(List.of());

        assertEquals("", service.retrieve("account-1", "今天天气如何", false));
        verify(retrieval, never()).search(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void retrievesFollowUpWithoutRepeatedFileWording() {
        when(bases.findByAccountIdOrderByCreatedAtAsc("account-1")).thenReturn(List.of());
        when(retrieval.search("account-1", null,
                "学习计划的确定和学习方式的选择", 5)).thenReturn(List.of());

        service.retrieve("account-1", "学习计划的确定和学习方式的选择", true);

        verify(retrieval).search("account-1", null,
                "学习计划的确定和学习方式的选择", 5);
    }

    @Test
    void blocksAnswerUntilNamedAudioFinishesIndexing() {
        KnowledgeBase base = base("base-1", "account-1");
        KnowledgeDocument document = document("标准录音 11.mp3", KnowledgeDocumentStatus.PROCESSING);
        when(bases.findByAccountIdOrderByCreatedAtAsc("account-1")).thenReturn(List.of(base));
        when(documents.findByKnowledgeBaseIdOrderByCreatedAtDesc("base-1"))
                .thenReturn(List.of(document));

        String context = service.retrieve("account-1", "刚刚标准录音文件里面是什么内容", false);

        assertTrue(context.contains("标准录音 11.mp3"));
        assertTrue(context.contains("仍在转写或建立索引"));
        assertTrue(RagContextService.isDocumentUnavailableNotice(context));
        verify(retrieval, never()).search(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void retrievesMostRecentUploadWhenQuestionOmitsFileReference() {
        KnowledgeBase base = base("base-1", "account-1");
        KnowledgeDocument document = document("标准录音 11.mp3", KnowledgeDocumentStatus.READY);
        document.setId("audio-1");
        when(bases.findByAccountIdOrderByCreatedAtAsc("account-1")).thenReturn(List.of(base));
        when(documents.findByKnowledgeBaseIdOrderByCreatedAtDesc("base-1"))
                .thenReturn(List.of(document));
        when(recentDocuments.find("account-1:user-1", "account-1")).thenReturn(Optional.of(
                new RecentKnowledgeDocumentContext.Entry("account-1", "base-1", "audio-1",
                        "标准录音 11.mp3", java.time.Instant.now().plusSeconds(60))));
        when(retrieval.search("account-1", "base-1", "audio-1", "它说了什么", 5))
                .thenReturn(List.of(new RetrievedChunk("base-1", "audio-1", "标准录音 11.mp3",
                        0, "你好。", 0.80)));

        String context = service.retrieve("account-1", "account-1:user-1", "它说了什么", false);

        assertTrue(context.contains("标准录音 11.mp3"));
        verify(retrieval).search("account-1", "base-1", "audio-1", "它说了什么", 5);
    }

    private static KnowledgeBase base(String id, String accountId) {
        KnowledgeBase base = new KnowledgeBase();
        base.setId(id);
        base.setAccountId(accountId);
        return base;
    }

    private static KnowledgeDocument document(String name, KnowledgeDocumentStatus status) {
        KnowledgeDocument document = new KnowledgeDocument();
        document.setOriginalFileName(name);
        document.setStatus(status);
        return document;
    }
}

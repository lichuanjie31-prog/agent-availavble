package com.youkeda.assistant.channel.web.attachment;

import com.youkeda.assistant.channel.web.WebPrincipal;
import com.youkeda.assistant.channel.web.WebResourceAccessException;
import com.youkeda.assistant.channel.web.WebResourceAccessService;
import com.youkeda.assistant.channel.web.conversation.WebConversation;
import com.youkeda.assistant.infrastructure.persistence.repository.WebAttachmentRepository;
import com.youkeda.assistant.infrastructure.persistence.repository.WebConversationRepository;
import com.youkeda.assistant.infrastructure.qwen.service.ImageUnderstandingService;
import com.youkeda.assistant.platform.knowledge.rag.DocumentParserPort;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WebAttachmentServiceTest {

    @TempDir
    Path storageRoot;

    private WebAttachmentRepository attachments;
    private WebConversationRepository conversations;
    private DocumentParserPort parser;
    private List<WebAttachment> rows;
    private WebAttachmentService service;

    @BeforeEach
    void setUp() {
        attachments = mock(WebAttachmentRepository.class);
        conversations = mock(WebConversationRepository.class);
        parser = mock(DocumentParserPort.class);
        ImageUnderstandingService vision = mock(ImageUnderstandingService.class);
        rows = new ArrayList<>();
        when(conversations.findById(7L)).thenReturn(Optional.of(conversation()));
        when(attachments.save(any(WebAttachment.class))).thenAnswer(invocation -> {
            WebAttachment value = invocation.getArgument(0);
            if (value.getId() == null) value.setId((long) rows.size() + 1);
            if (!rows.contains(value)) rows.add(value);
            return value;
        });
        when(attachments.findByConversationIdAndStatusNotOrderByCreatedAtAsc(
                7L, WebAttachment.Status.DELETED)).thenAnswer(invocation -> rows.stream()
                .filter(value -> value.getStatus() != WebAttachment.Status.DELETED)
                .toList());
        when(attachments.findByIdAndConversationId(1L, 7L)).thenAnswer(invocation ->
                rows.stream().filter(value -> Long.valueOf(1L).equals(value.getId())).findFirst());
        when(parser.extractText("course.pdf", "pdf".getBytes())).thenReturn("parsed text");
        Executor direct = Runnable::run;
        service = new WebAttachmentService(attachments, conversations,
                new WebResourceAccessService(), parser, vision, storageRoot, 20L, direct);
        WebPrincipal.bind(new WebPrincipal(WebPrincipal.USER, "user-1"));
    }

    @AfterEach
    void tearDown() {
        WebPrincipal.unbind();
    }

    @Test
    void uploadUsesRandomStorageKeyAndBecomesReadyAfterParsing() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "course.pdf", "application/pdf", "pdf".getBytes());

        WebAttachmentResponse uploaded = service.upload("user-1", 7L, file);
        List<WebAttachmentResponse> listed = service.list("user-1", 7L);

        assertThat(uploaded.status()).isEqualTo("PROCESSING");
        assertThat(listed).singleElement().satisfies(value -> {
            assertThat(value.status()).isEqualTo("READY");
            assertThat(value.fileName()).isEqualTo("course.pdf");
        });
        assertThat(rows.getFirst().getStorageKey()).doesNotContain("course.pdf");
        assertThat(Files.exists(storageRoot.resolve(rows.getFirst().getStorageKey()))).isTrue();
        assertThat(rows.getFirst().getExtractedText()).isEqualTo("parsed text");
    }

    @Test
    void uploadRejectsUnsupportedTypeAndOversizedFile() {
        MockMultipartFile image = new MockMultipartFile(
                "file", "photo.gif", "image/gif", new byte[]{1});
        MockMultipartFile large = new MockMultipartFile(
                "file", "large.txt", "text/plain", new byte[21]);

        assertThatThrownBy(() -> service.upload("user-1", 7L, image))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("文件格式");
        assertThatThrownBy(() -> service.upload("user-1", 7L, large))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("大小");
    }

    @Test
    void anonymousUserCannotUploadFile() {
        WebPrincipal.bind(new WebPrincipal(WebPrincipal.ANONYMOUS, "anon-1"));
        MockMultipartFile file = new MockMultipartFile(
                "file", "course.pdf", "application/pdf", "pdf".getBytes());

        assertThatThrownBy(() -> service.upload("anon-1", 7L, file))
                .isInstanceOf(WebResourceAccessException.class)
                .extracting("errorCode")
                .isEqualTo(WebResourceAccessService.WEB_AUTH_REQUIRED);
    }

    @Test
    void deletedAttachmentCannotBeUsedAsAgentContext() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "course.pdf", "application/pdf", "pdf".getBytes());
        service.upload("user-1", 7L, file);

        service.delete("user-1", 7L, 1L);

        assertThat(service.list("user-1", 7L)).isEmpty();
        assertThatThrownBy(() -> service.contextParts(
                "user-1", 7L, List.of("1")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("不可用");
    }

    private static WebConversation conversation() {
        WebConversation conversation = new WebConversation();
        conversation.setId(7L);
        conversation.setOwnerId("user-1");
        conversation.setStatus(WebConversation.Status.ACTIVE);
        return conversation;
    }
}

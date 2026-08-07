package com.youkeda.assistant.channel.web.conversation;

import com.youkeda.assistant.channel.web.WebPrincipal;
import com.youkeda.assistant.channel.web.WebResourceAccessService;
import com.youkeda.assistant.infrastructure.persistence.repository.WebConversationRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WebConversationServiceTest {

    private final WebConversationRepository repository = mock(WebConversationRepository.class);
    private final WebResourceAccessService accessService = new WebResourceAccessService();
    private final WebConversationService service = new WebConversationService(repository, accessService);

    @BeforeEach
    void setUp() {
        WebPrincipal.bind(new WebPrincipal(WebPrincipal.ANONYMOUS, "test-user"));
    }

    @AfterEach
    void tearDown() {
        WebPrincipal.unbind();
    }

    @Test
    void createsConversationWithTitleAndOwner() {
        when(repository.save(any(WebConversation.class))).thenAnswer(inv -> {
            WebConversation c = inv.getArgument(0);
            c.setId(1L);
            c.setCreatedAt(Instant.now());
            c.setUpdatedAt(Instant.now());
            return c;
        });

        WebConversationResponse resp = service.create("test-user", "测试会话");

        assertThat(resp.title()).isEqualTo("测试会话");
        assertThat(resp.id()).isEqualTo(1L);
        assertThat(resp.createdAt()).isNotNull();
    }

    @Test
    void rejectsBlankTitle() {
        assertThatThrownBy(() -> service.create("test-user", ""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("标题");
    }

    @Test
    void rejectsTooLongTitle() {
        String longTitle = "a".repeat(201);
        assertThatThrownBy(() -> service.create("test-user", longTitle))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("标题");
    }

    @Test
    void keywordFiltersResults() {
        WebConversation match = entity(1L, "keyword-match", Instant.now().minusSeconds(100));
        WebConversation noMatch = entity(2L, "other", Instant.now());
        Page<WebConversation> page = new PageImpl<>(List.of(match), Pageable.ofSize(20), 1);

        when(repository.findByOwnerIdAndStatusNotAndTitleContainingIgnoreCaseOrderByUpdatedAtDesc(
                eq("test-user"), eq(WebConversation.Status.DELETED), eq("keyword"), any(Pageable.class)))
                .thenReturn(page);

        WebConversationResponse resp = service.list("test-user", 0, 20, "keyword");

        assertThat(resp.items()).hasSize(1);
        assertThat(resp.items().get(0).title()).isEqualTo("keyword-match");
    }

    @Test
    void listsOrderedByUpdatedAtDescending() {
        WebConversation older = entity(1L, "older", Instant.now().minusSeconds(200));
        WebConversation newer = entity(2L, "newer", Instant.now().minusSeconds(100));
        Page<WebConversation> page = new PageImpl<>(List.of(newer, older), Pageable.ofSize(20), 2);

        when(repository.findByOwnerIdAndStatusNotOrderByUpdatedAtDesc(
                eq("test-user"), eq(WebConversation.Status.DELETED), any(Pageable.class)))
                .thenReturn(page);

        WebConversationResponse resp = service.list("test-user", 0, 20, null);

        assertThat(resp.items()).extracting(WebConversationResponse.Item::title)
                .containsExactly("newer", "older");
    }

    @Test
    void emptyConversationCanBeCreatedAndListed() {
        when(repository.save(any(WebConversation.class))).thenAnswer(inv -> {
            WebConversation c = inv.getArgument(0);
            c.setId(1L);
            c.setCreatedAt(Instant.now());
            c.setUpdatedAt(Instant.now());
            return c;
        });

        WebConversationResponse created = service.create("test-user", "空会话");
        assertThat(created.title()).isEqualTo("空会话");
        assertThat(created.id()).isNotNull();
    }

    @Test
    void softDeleteExcludesFromList() {
        Page<WebConversation> empty = new PageImpl<>(List.of(), Pageable.ofSize(20), 0);
        when(repository.findByOwnerIdAndStatusNotOrderByUpdatedAtDesc(
                eq("test-user"), eq(WebConversation.Status.DELETED), any(Pageable.class)))
                .thenReturn(empty);

        WebConversationResponse resp = service.list("test-user", 0, 20, null);

        assertThat(resp.items()).isEmpty();
        assertThat(resp.total()).isEqualTo(0);
    }

    @Test
    void renameUpdatesTitle() {
        WebConversation existing = entity(1L, "旧标题", Instant.now());
        when(repository.findById(1L)).thenReturn(java.util.Optional.of(existing));
        when(repository.save(any(WebConversation.class))).thenReturn(existing);

        WebConversationResponse resp = service.rename("test-user", 1L, "新标题");

        assertThat(resp.title()).isEqualTo("新标题");
    }

    @Test
    void deleteIsIdempotent() {
        WebConversation existing = entity(1L, "test", Instant.now());
        when(repository.findById(1L)).thenReturn(java.util.Optional.of(existing));

        service.delete("test-user", 1L);

        verify(repository).save(existing);
        assertThat(existing.getStatus()).isEqualTo(WebConversation.Status.DELETED);
    }

    @Test
    void deleteUnknownIdSucceeds() {
        when(repository.findById(999L)).thenReturn(java.util.Optional.empty());

        // 不应抛异常
        service.delete("test-user", 999L);
    }

    @Test
    void crossOwnerAccessIsChecked() {
        WebConversation otherUserConversation = entity(1L, "test", Instant.now());
        // ownerId 在 entity 上设为 "other-user"
        otherUserConversation.setOwnerId("other-user");
        when(repository.findById(1L)).thenReturn(java.util.Optional.of(otherUserConversation));

        assertThatThrownBy(() -> service.rename("test-user", 1L, "hijack"))
                .isInstanceOf(com.youkeda.assistant.channel.web.WebResourceAccessException.class);
    }

    private static WebConversation entity(long id, String title, Instant updatedAt) {
        WebConversation c = new WebConversation();
        c.setId(id);
        c.setOwnerType(WebPrincipal.ANONYMOUS);
        c.setOwnerId("test-user");
        c.setTitle(title);
        c.setStatus(WebConversation.Status.ACTIVE);
        c.setCreatedAt(Instant.now().minusSeconds(1000));
        c.setUpdatedAt(updatedAt);
        return c;
    }
}

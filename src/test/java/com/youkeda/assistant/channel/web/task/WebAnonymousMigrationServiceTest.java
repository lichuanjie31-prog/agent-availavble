package com.youkeda.assistant.channel.web.task;

import com.youkeda.assistant.channel.web.WebPrincipal;
import com.youkeda.assistant.channel.web.conversation.WebConversation;
import com.youkeda.assistant.infrastructure.persistence.repository.WebConversationRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** WebAnonymousMigrationService 迁移幂等与异常测试。 */
class WebAnonymousMigrationServiceTest {

    private final WebConversationRepository repository = mock(WebConversationRepository.class);
    private final WebAnonymousMigrationService service = new WebAnonymousMigrationService(repository);

    @AfterEach
    void tearDown() {
        WebPrincipal.unbind();
    }

    /* ---- 正常迁移 ---- */

    @Test
    void migrateAnonymousConversationsToUser() {
        WebConversation c1 = conversation(1L, WebPrincipal.ANONYMOUS, "anon-1");
        WebConversation c2 = conversation(2L, WebPrincipal.ANONYMOUS, "anon-1");
        when(repository.findByOwnerIdAndOwnerTypeAndStatus(
                "anon-1", WebPrincipal.ANONYMOUS, WebConversation.Status.ACTIVE))
                .thenReturn(List.of(c1, c2));
        when(repository.save(any(WebConversation.class))).thenAnswer(inv -> inv.getArgument(0));

        int migrated = service.migrate("anon-1", "alice");

        assertThat(migrated).isEqualTo(2);
        assertThat(c1.getOwnerType()).isEqualTo(WebPrincipal.USER);
        assertThat(c1.getOwnerId()).isEqualTo("alice");
        assertThat(c2.getOwnerType()).isEqualTo(WebPrincipal.USER);
        assertThat(c2.getOwnerId()).isEqualTo("alice");
        verify(repository).save(c1);
        verify(repository).save(c2);
    }

    /* ---- 幂等：重复迁移不会重复处理 ---- */

    @Test
    void repeatedMigrationIsIdempotent() {
        // 第一次迁移
        WebConversation c1 = conversation(1L, WebPrincipal.ANONYMOUS, "anon-2");
        when(repository.findByOwnerIdAndOwnerTypeAndStatus(
                "anon-2", WebPrincipal.ANONYMOUS, WebConversation.Status.ACTIVE))
                .thenReturn(List.of(c1));
        when(repository.save(any(WebConversation.class))).thenAnswer(inv -> inv.getArgument(0));

        int first = service.migrate("anon-2", "bob");
        assertThat(first).isEqualTo(1);

        // 第二次迁移：匿名会话已不存在
        when(repository.findByOwnerIdAndOwnerTypeAndStatus(
                "anon-2", WebPrincipal.ANONYMOUS, WebConversation.Status.ACTIVE))
                .thenReturn(List.of());

        int second = service.migrate("anon-2", "bob");
        assertThat(second).isEqualTo(0);
    }

    /* ---- 边界条件 ---- */

    @Test
    void migrateWithNullAnonymousOwnerReturnsZero() {
        assertThat(service.migrate(null, "alice")).isEqualTo(0);
        verify(repository, never()).findByOwnerIdAndOwnerTypeAndStatus(any(), any(), any());
    }

    @Test
    void migrateWithBlankAnonymousOwnerReturnsZero() {
        assertThat(service.migrate("  ", "alice")).isEqualTo(0);
        verify(repository, never()).findByOwnerIdAndOwnerTypeAndStatus(any(), any(), any());
    }

    @Test
    void migrateWithNullUserOwnerReturnsZero() {
        assertThat(service.migrate("anon-1", null)).isEqualTo(0);
        verify(repository, never()).findByOwnerIdAndOwnerTypeAndStatus(any(), any(), any());
    }

    @Test
    void migrateSameOwnerReturnsZero() {
        assertThat(service.migrate("same-user", "same-user")).isEqualTo(0);
        verify(repository, never()).findByOwnerIdAndOwnerTypeAndStatus(any(), any(), any());
    }

    @Test
    void migrateNoConversationsReturnsZero() {
        when(repository.findByOwnerIdAndOwnerTypeAndStatus(
                "anon-empty", WebPrincipal.ANONYMOUS, WebConversation.Status.ACTIVE))
                .thenReturn(List.of());

        assertThat(service.migrate("anon-empty", "alice")).isEqualTo(0);
    }

    /* ---- 迁移失败保留源数据 ---- */

    @Test
    void partialFailurePreservesOtherConversations() {
        WebConversation c1 = conversation(1L, WebPrincipal.ANONYMOUS, "anon-3");
        WebConversation c2 = conversation(2L, WebPrincipal.ANONYMOUS, "anon-3");
        when(repository.findByOwnerIdAndOwnerTypeAndStatus(
                "anon-3", WebPrincipal.ANONYMOUS, WebConversation.Status.ACTIVE))
                .thenReturn(List.of(c1, c2));
        // 第一次保存成功，第二次抛异常
        when(repository.save(c1)).thenReturn(c1);
        when(repository.save(c2)).thenThrow(new RuntimeException("DB error"));

        int migrated = service.migrate("anon-3", "charlie");

        // c1 迁移成功，c2 失败但不中断
        assertThat(migrated).isEqualTo(1);
        assertThat(c1.getOwnerType()).isEqualTo(WebPrincipal.USER);
        assertThat(c1.getOwnerId()).isEqualTo("charlie");
        // c2 保留匿名数据（ownerType 未变，因为在 save 时才抛异常）
    }

    /* ---- 工具方法 ---- */

    private static WebConversation conversation(long id, String ownerType, String ownerId) {
        WebConversation c = new WebConversation();
        c.setId(id);
        c.setOwnerType(ownerType);
        c.setOwnerId(ownerId);
        c.setTitle("测试会话");
        c.setStatus(WebConversation.Status.ACTIVE);
        c.setCreatedAt(Instant.now());
        c.setUpdatedAt(Instant.now());
        return c;
    }
}

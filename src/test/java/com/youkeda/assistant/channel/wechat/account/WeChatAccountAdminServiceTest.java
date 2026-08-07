package com.youkeda.assistant.channel.wechat.account;

import com.youkeda.assistant.channel.wechat.account.dto.WeChatSessionResponse;
import com.youkeda.assistant.channel.wechat.client.WeChatClientManager;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class WeChatAccountAdminServiceTest {
    private final WeChatClientManager manager = mock(WeChatClientManager.class);
    private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    private final EntityManager entityManager = mock(EntityManager.class);
    private final WeChatAccountAdminService service =
            new WeChatAccountAdminService(manager, jdbcTemplate, entityManager);

    @Test
    void rejectsUnsafeBatchSizeBeforeCreatingClients() {
        assertThrows(IllegalArgumentException.class,
                () -> service.createBatch("账号", 6));
        verifyNoInteractions(manager);
    }

    @Test
    void delegatesValidBatchToClientManager() {
        List<WeChatSessionResponse> expected = List.of(mock(WeChatSessionResponse.class));
        when(manager.createLoginSessions("测试账号", 2)).thenReturn(expected);

        List<WeChatSessionResponse> actual = service.createBatch("测试账号", 2);

        assertEquals(expected, actual);
        verify(manager).createLoginSessions("测试账号", 2);
    }
    @Test
    void delegatesRenameToClientManager() {
        WeChatSessionResponse expected = mock(WeChatSessionResponse.class);
        when(manager.rename("account-1", "客服账号")).thenReturn(expected);

        WeChatSessionResponse actual = service.rename("account-1", "客服账号");

        assertEquals(expected, actual);
        verify(manager).rename("account-1", "客服账号");
    }
}

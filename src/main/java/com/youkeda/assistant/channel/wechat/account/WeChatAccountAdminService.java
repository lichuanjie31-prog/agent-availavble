package com.youkeda.assistant.channel.wechat.account;

import com.youkeda.assistant.channel.wechat.account.dto.WeChatSessionResponse;
import com.youkeda.assistant.channel.wechat.client.WeChatClientManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.EntityManager;

import java.util.List;

@Service
public class WeChatAccountAdminService {
    private final WeChatClientManager clientManager;
    private final JdbcTemplate jdbcTemplate;
    private final EntityManager entityManager;

    public WeChatAccountAdminService(WeChatClientManager clientManager,
                                     JdbcTemplate jdbcTemplate,
                                     EntityManager entityManager) {
        this.clientManager = clientManager;
        this.jdbcTemplate = jdbcTemplate;
        this.entityManager = entityManager;
    }

    public List<WeChatSessionResponse> createBatch(String namePrefix, int count) {
        if (count < 1 || count > 5) {
            throw new IllegalArgumentException("单次只能添加 1 到 5 个账号");
        }
        String prefix = namePrefix == null || namePrefix.isBlank()
                ? "微信账号" : namePrefix.trim();
        return clientManager.createLoginSessions(prefix, count);
    }

    public WeChatSessionResponse rename(String accountId, String displayName) {
        return clientManager.rename(accountId, displayName);
    }

    /** 先关闭运行时 client，再在同一事务内删除账号和可选历史。 */
    @Transactional
    public DeleteAccountResponse deletePermanently(String accountId, boolean deleteHistory) {
        clientManager.stop(accountId);
        // stop() 修改了 JPA 实体；先落库并脱离持久化上下文，避免随后物理删除时被重新 flush。
        entityManager.flush();
        entityManager.clear();
        int messages = 0;
        int turns = 0;
        int memories = 0;
        int reminders = 0;
        if (deleteHistory) {
            String prefix = accountId + ":%";
            reminders = jdbcTemplate.update("DELETE FROM reminder WHERE user_id LIKE ?", prefix);
            memories = jdbcTemplate.update("DELETE FROM long_term_memory WHERE user_id LIKE ?", prefix);
            messages = jdbcTemplate.update("DELETE FROM chat_message WHERE user_id LIKE ?", prefix);
            turns = jdbcTemplate.update("DELETE FROM conversation_turn WHERE user_id LIKE ?", prefix);
        }
        int accounts = jdbcTemplate.update(
                "DELETE FROM wechat_account WHERE account_id = ? AND enabled = false", accountId);
        if (accounts != 1) {
            throw new IllegalStateException("账号未能安全删除，请刷新后重试");
        }
        return new DeleteAccountResponse(accountId, deleteHistory,
                messages, turns, memories, reminders);
    }
}

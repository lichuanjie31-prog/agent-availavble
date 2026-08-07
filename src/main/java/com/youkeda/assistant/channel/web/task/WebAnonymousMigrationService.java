package com.youkeda.assistant.channel.web.task;

import com.youkeda.assistant.channel.web.WebPrincipal;
import com.youkeda.assistant.channel.web.conversation.WebConversation;
import com.youkeda.assistant.infrastructure.persistence.repository.WebConversationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * 匿名会话迁移到登录账号。
 *
 * <p>登录成功后的首个工作台请求触发迁移。
 * 迁移必须幂等，可重复调用且不重复迁移；失败时保留源数据。
 */
@Service
public class WebAnonymousMigrationService {

    private static final Logger log = LoggerFactory.getLogger(WebAnonymousMigrationService.class);

    private final WebConversationRepository conversations;

    public WebAnonymousMigrationService(WebConversationRepository conversations) {
        this.conversations = conversations;
    }

    /**
     * 将匿名会话迁移到登录用户。
     *
     * @param anonymousOwnerId 匿名用户标识（浏览器 userId）
     * @param userOwnerId      登录用户标识（Spring Security 用户名）
     * @return 迁移的会话数量
     */
    @Transactional
    public int migrate(String anonymousOwnerId, String userOwnerId) {
        if (anonymousOwnerId == null || anonymousOwnerId.isBlank()) {
            return 0;
        }
        if (userOwnerId == null || userOwnerId.isBlank()) {
            return 0;
        }
        if (anonymousOwnerId.equals(userOwnerId)) {
            return 0;
        }

        List<WebConversation> anonymousConversations =
                conversations.findByOwnerIdAndOwnerTypeAndStatus(
                        anonymousOwnerId, WebPrincipal.ANONYMOUS, WebConversation.Status.ACTIVE);

        if (anonymousConversations.isEmpty()) {
            return 0;
        }

        int migrated = 0;
        for (WebConversation conversation : anonymousConversations) {
            try {
                conversation.setOwnerType(WebPrincipal.USER);
                conversation.setOwnerId(userOwnerId);
                conversation.setUpdatedAt(Instant.now());
                conversations.save(conversation);
                migrated++;
            } catch (Exception error) {
                log.warn("迁移会话 {} 失败，保留匿名数据: {}",
                        conversation.getId(), error.getMessage());
            }
        }

        log.info("匿名会话迁移完成: {} -> {}, 共迁移 {} 个会话",
                anonymousOwnerId, userOwnerId, migrated);
        return migrated;
    }
}

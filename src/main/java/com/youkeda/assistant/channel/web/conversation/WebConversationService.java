package com.youkeda.assistant.channel.web.conversation;

import com.youkeda.assistant.channel.web.WebPrincipal;
import com.youkeda.assistant.channel.web.WebResourceAccessService;
import com.youkeda.assistant.infrastructure.persistence.repository.WebConversationRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Web 会话业务逻辑。
 *
 * <p>所有写操作均校验当前请求身份与资源归属一致。
 */
@Service
public class WebConversationService {

    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_PAGE_SIZE = 100;

    private final WebConversationRepository repository;
    private final WebResourceAccessService accessService;

    public WebConversationService(WebConversationRepository repository,
                                  WebResourceAccessService accessService) {
        this.repository = repository;
        this.accessService = accessService;
    }

    /**
     * 分页列出当前用户的会话，按更新时间倒序。
     *
     * @param ownerId 拥有者标识
     * @param page    页码（0 起）
     * @param size    每页条数（1-100）
     * @param keyword 标题关键字过滤，可为 {@code null} 或空
     */
    @Transactional(readOnly = true)
    public WebConversationResponse list(String ownerId, int page, int size, String keyword) {
        if (page < 0) throw new IllegalArgumentException("页码不能为负数");
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("每页条数必须在 1 到 " + MAX_PAGE_SIZE + " 之间");
        }
        Page<WebConversation> result;
        PageRequest pageable = PageRequest.of(page, size);
        if (keyword == null || keyword.isBlank()) {
            result = repository.findByOwnerIdAndStatusNotOrderByUpdatedAtDesc(
                    ownerId, WebConversation.Status.DELETED, pageable);
        } else {
            result = repository.findByOwnerIdAndStatusNotAndTitleContainingIgnoreCaseOrderByUpdatedAtDesc(
                    ownerId, WebConversation.Status.DELETED, keyword.trim(), pageable);
        }
        return WebConversationResponse.page(result);
    }

    /**
     * 创建新会话。
     *
     * @param ownerId 拥有者标识
     * @param title   会话标题（不能为空，最长 {@value #MAX_TITLE_LENGTH} 字符）
     */
    @Transactional
    public WebConversationResponse create(String ownerId, String title) {
        validateTitle(title);
        WebConversation c = new WebConversation();
        c.setOwnerType(WebPrincipal.current().type());
        c.setOwnerId(ownerId);
        c.setTitle(title.trim());
        c.setStatus(WebConversation.Status.ACTIVE);
        c.setCreatedAt(Instant.now());
        c.setUpdatedAt(Instant.now());
        return WebConversationResponse.of(repository.save(c));
    }

    /**
     * 重命名会话。校验归属后更新标题。
     */
    @Transactional
    public WebConversationResponse rename(String ownerId, long id, String title) {
        validateTitle(title);
        WebConversation c = repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("会话不存在"));
        accessService.requireOwner(c.getOwnerId());
        c.setTitle(title.trim());
        c.setUpdatedAt(Instant.now());
        return WebConversationResponse.of(repository.save(c));
    }

    /**
     * 删除会话（软删除，幂等）。
     *
     * <p>已删除或不存在均视为成功。
     */
    @Transactional
    public void delete(String ownerId, long id) {
        repository.findById(id).ifPresent(c -> {
            accessService.requireOwner(c.getOwnerId());
            c.setStatus(WebConversation.Status.DELETED);
            c.setUpdatedAt(Instant.now());
            repository.save(c);
        });
    }

    private void validateTitle(String title) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("标题不能为空");
        }
        if (title.length() > MAX_TITLE_LENGTH) {
            throw new IllegalArgumentException("标题最长 " + MAX_TITLE_LENGTH + " 字符");
        }
    }
}

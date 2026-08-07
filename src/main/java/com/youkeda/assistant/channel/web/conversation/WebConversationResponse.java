package com.youkeda.assistant.channel.web.conversation;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.data.domain.Page;

import java.time.Instant;
import java.util.List;

/**
 * 会话 API 响应。
 *
 * <p>创建返回 {@code id/title/createdAt}，列表返回 {@code items/page/size/total}。
 * 未设置的字段在 JSON 中省略。
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record WebConversationResponse(
        Long id,
        String title,
        Instant createdAt,
        Instant updatedAt,
        List<Item> items,
        Integer page,
        Integer size,
        Long total) {

    public record Item(Long id, String title, Instant createdAt, Instant updatedAt) {
    }

    /** 从实体构建单条响应。 */
    static WebConversationResponse of(WebConversation c) {
        return new WebConversationResponse(
                c.getId(), c.getTitle(), c.getCreatedAt(), c.getUpdatedAt(),
                null, null, null, null);
    }

    /** 从分页结果构建列表响应。 */
    static WebConversationResponse page(Page<WebConversation> result) {
        List<Item> items = result.getContent().stream()
                .map(c -> new Item(c.getId(), c.getTitle(), c.getCreatedAt(), c.getUpdatedAt()))
                .toList();
        return new WebConversationResponse(
                null, null, null, null,
                items, result.getNumber(), result.getSize(), result.getTotalElements());
    }
}

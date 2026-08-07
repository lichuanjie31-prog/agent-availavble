package com.youkeda.assistant.channel.web.message;

import com.youkeda.assistant.channel.web.WebResourceAccessService;
import com.youkeda.assistant.channel.web.conversation.WebConversation;
import com.youkeda.assistant.infrastructure.persistence.repository.ChatMessageRepository;
import com.youkeda.assistant.infrastructure.persistence.repository.WebConversationRepository;
import com.youkeda.assistant.platform.memory.conversation.model.ChatMessage;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
public class WebMessageService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> DISPLAY_ROLES = Set.of("user", "assistant");

    private final ChatMessageRepository messages;
    private final WebConversationRepository conversations;
    private final WebResourceAccessService accessService;

    public WebMessageService(ChatMessageRepository messages,
                             WebConversationRepository conversations,
                             WebResourceAccessService accessService) {
        this.messages = messages;
        this.conversations = conversations;
        this.accessService = accessService;
    }

    @Transactional(readOnly = true)
    public WebMessageResponse history(String ownerId, long conversationId,
                                      Long cursor, int limit) {
        requireConversation(ownerId, conversationId);
        validateLimit(limit);
        long beforeId = cursor == null ? Long.MAX_VALUE : cursor;
        List<ChatMessage> rows = messages.findByUserIdAndIdLessThanOrderByIdDesc(
                memoryKey(ownerId, conversationId), beforeId,
                PageRequest.of(0, limit + 1));
        boolean hasOlder = rows.size() > limit;
        List<WebMessage> displayable = rows.stream()
                .filter(WebMessageService::isDisplayable)
                .limit(limit)
                .map(WebMessage::from)
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        Collections.reverse(displayable);
        Long nextCursor = hasOlder && !displayable.isEmpty()
                ? displayable.getFirst().id() : null;
        return new WebMessageResponse(displayable, nextCursor);
    }

    @Transactional
    public WebMessage reserveUserMessage(String ownerId, long conversationId,
                                         String clientMessageId, String content) {
        return reserve(ownerId, conversationId, clientMessageId, content).message();
    }

    @Transactional
    public Reservation reserve(String ownerId, long conversationId,
                               String clientMessageId, String content) {
        requireConversation(ownerId, conversationId);
        requireText(clientMessageId, "clientMessageId");
        requireText(content, "message");
        String key = memoryKey(ownerId, conversationId);
        Optional<ChatMessage> existing = messages.findByUserIdAndExternalMessageId(
                key, clientMessageId);
        if (existing.isPresent()) {
            return new Reservation(WebMessage.from(existing.get()), false);
        }

        ChatMessage message = new ChatMessage();
        message.setUserId(key);
        message.setRole("user");
        message.setContent(content.trim());
        message.setMessageType("text");
        message.setExternalMessageId(clientMessageId);
        message.setTimestamp(LocalDateTime.now());
        try {
            return new Reservation(WebMessage.from(messages.save(message)), true);
        } catch (DataIntegrityViolationException duplicate) {
            WebMessage existingMessage = messages.findByUserIdAndExternalMessageId(
                            key, clientMessageId)
                    .map(WebMessage::from)
                    .orElseThrow(() -> duplicate);
            return new Reservation(existingMessage, false);
        }
    }

    public record Reservation(WebMessage message, boolean created) { }

    private WebConversation requireConversation(String ownerId, long conversationId) {
        WebConversation conversation = conversations.findById(conversationId)
                .filter(value -> value.getStatus() != WebConversation.Status.DELETED)
                .orElseThrow(() -> new IllegalArgumentException("会话不存在"));
        accessService.requireOwner(conversation.getOwnerId());
        if (!conversation.getOwnerId().equals(ownerId)) {
            throw new IllegalArgumentException("会话归属参数无效");
        }
        return conversation;
    }

    private static boolean isDisplayable(ChatMessage message) {
        return DISPLAY_ROLES.contains(message.getRole())
                && (message.getMessageType() == null
                || "text".equals(message.getMessageType()))
                && message.getContent() != null
                && !message.getContent().isBlank();
    }

    private static void validateLimit(int limit) {
        if (limit < 1 || limit > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("每页消息数必须在 1 到 100 之间");
        }
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " 不能为空");
        }
    }

    private static String memoryKey(String ownerId, long conversationId) {
        return ownerId + ":" + conversationId;
    }
}

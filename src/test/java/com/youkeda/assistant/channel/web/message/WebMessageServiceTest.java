package com.youkeda.assistant.channel.web.message;

import com.youkeda.assistant.channel.web.WebPrincipal;
import com.youkeda.assistant.channel.web.WebResourceAccessService;
import com.youkeda.assistant.channel.web.conversation.WebConversation;
import com.youkeda.assistant.infrastructure.persistence.repository.ChatMessageRepository;
import com.youkeda.assistant.infrastructure.persistence.repository.WebConversationRepository;
import com.youkeda.assistant.platform.memory.conversation.model.ChatMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WebMessageServiceTest {

    private ChatMessageRepository messages;
    private WebConversationRepository conversations;
    private WebMessageService service;

    @BeforeEach
    void setUp() {
        messages = mock(ChatMessageRepository.class);
        conversations = mock(WebConversationRepository.class);
        service = new WebMessageService(messages, conversations, new WebResourceAccessService());
        WebPrincipal.bind(new WebPrincipal(WebPrincipal.USER, "user-1"));
        when(conversations.findById(7L)).thenReturn(Optional.of(conversation(7L, "user-1")));
    }

    @AfterEach
    void tearDown() {
        WebPrincipal.unbind();
    }

    @Test
    void historyReturnsDisplayMessagesChronologicallyAndExposesOlderCursor() {
        List<ChatMessage> newestFirst = List.of(
                message(15L, "assistant", "second answer", "text"),
                message(14L, "assistant", "internal tool call", "tool_call"),
                message(13L, "user", "second question", "text"),
                message(12L, "assistant", "first answer", "text"));
        when(messages.findByUserIdAndIdLessThanOrderByIdDesc(
                eq("user-1:7"), eq(Long.MAX_VALUE), any(Pageable.class)))
                .thenReturn(newestFirst);

        WebMessageResponse result = service.history("user-1", 7L, null, 3);

        assertThat(result.items()).extracting(WebMessage::id)
                .containsExactly(12L, 13L, 15L);
        assertThat(result.items()).extracting(WebMessage::role)
                .containsExactly("ASSISTANT", "USER", "ASSISTANT");
        assertThat(result.nextCursor()).isEqualTo(12L);
    }

    @Test
    void historyUsesCursorToLoadOnlyOlderMessages() {
        when(messages.findByUserIdAndIdLessThanOrderByIdDesc(
                eq("user-1:7"), eq(12L), any(Pageable.class)))
                .thenReturn(List.of(message(11L, "user", "older", "text")));

        WebMessageResponse result = service.history("user-1", 7L, 12L, 3);

        assertThat(result.items()).extracting(WebMessage::id).containsExactly(11L);
        assertThat(result.nextCursor()).isNull();
    }

    @Test
    void reserveUserMessageReturnsExistingRowForDuplicateClientMessageId() {
        ChatMessage existing = message(21L, "user", "hello", "text");
        existing.setExternalMessageId("client-1");
        when(messages.findByUserIdAndExternalMessageId("user-1:7", "client-1"))
                .thenReturn(Optional.of(existing));

        WebMessage result = service.reserveUserMessage(
                "user-1", 7L, "client-1", "hello");

        assertThat(result.id()).isEqualTo(21L);
        verify(messages, never()).save(any(ChatMessage.class));
    }

    @Test
    void reserveUserMessagePersistsIdempotencyKeyForNewMessage() {
        when(messages.findByUserIdAndExternalMessageId("user-1:7", "client-2"))
                .thenReturn(Optional.empty());
        when(messages.save(any(ChatMessage.class))).thenAnswer(invocation -> {
            ChatMessage saved = invocation.getArgument(0);
            saved.setId(22L);
            return saved;
        });

        WebMessage result = service.reserveUserMessage(
                "user-1", 7L, "client-2", "new question");

        assertThat(result.id()).isEqualTo(22L);
        assertThat(result.content()).isEqualTo("new question");
        verify(messages).save(any(ChatMessage.class));
    }

    private static WebConversation conversation(long id, String ownerId) {
        WebConversation conversation = new WebConversation();
        conversation.setId(id);
        conversation.setOwnerId(ownerId);
        conversation.setStatus(WebConversation.Status.ACTIVE);
        return conversation;
    }

    private static ChatMessage message(long id, String role, String content, String type) {
        ChatMessage message = new ChatMessage();
        message.setId(id);
        message.setRole(role);
        message.setContent(content);
        message.setMessageType(type);
        message.setTimestamp(LocalDateTime.of(2026, 8, 3, 10, 0));
        return message;
    }
}

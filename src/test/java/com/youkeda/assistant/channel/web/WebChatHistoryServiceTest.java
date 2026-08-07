package com.youkeda.assistant.channel.web;

import com.youkeda.assistant.infrastructure.persistence.repository.ChatMessageRepository;
import com.youkeda.assistant.platform.memory.conversation.model.ChatMessage;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WebChatHistoryServiceTest {
    @Test
    void returnsDisplayableMessagesInChronologicalOrder() {
        ChatMessageRepository repository = mock(ChatMessageRepository.class);
        ChatMessage user = message(1L, "user", "你好", "text");
        ChatMessage toolCall = message(2L, "assistant", "调用工具", "tool_call");
        ChatMessage assistant = message(3L, "assistant", "你好呀", "text");
        when(repository.findTop500ByUserIdOrderByIdDesc("u1:c1"))
                .thenReturn(List.of(assistant, toolCall, user));

        List<WebChatHistoryMessage> history =
                new WebChatHistoryService(repository).find("u1", "c1");

        assertThat(history).extracting(WebChatHistoryMessage::content)
                .containsExactly("你好", "你好呀");
        verify(repository).findTop500ByUserIdOrderByIdDesc("u1:c1");
    }

    private static ChatMessage message(Long id, String role, String content, String type) {
        ChatMessage message = new ChatMessage();
        message.setId(id);
        message.setRole(role);
        message.setContent(content);
        message.setMessageType(type);
        message.setTimestamp(LocalDateTime.now());
        return message;
    }
}

package com.youkeda.assistant.channel.web;

import com.youkeda.assistant.infrastructure.persistence.repository.ChatMessageRepository;
import com.youkeda.assistant.platform.memory.conversation.model.ChatMessage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 从持久化会话中读取 Web 页面可展示的消息。 */
@Service
public  class WebChatHistoryService {
    private static final Set<String> DISPLAY_ROLES = Set.of("user", "assistant");
    private final ChatMessageRepository messages;

    public WebChatHistoryService(ChatMessageRepository messages) { this.messages = messages; }

    @Transactional(readOnly = true)
    public List<WebChatHistoryMessage> find(String userId, String conversationId) {
        String memoryKey = userId + ":" + conversationId;
        List<ChatMessage> rows = new ArrayList<>(
                messages.findTop500ByUserIdOrderByIdDesc(memoryKey));
        Collections.reverse(rows);
        return rows.stream()
                .filter(message -> DISPLAY_ROLES.contains(message.getRole()))
                .filter(message -> message.getMessageType() == null
                        || "text".equals(message.getMessageType()))
                .filter(message -> message.getContent() != null
                        && !message.getContent().isBlank())
                .map(message -> new WebChatHistoryMessage(message.getRole(),
                        message.getContent(), message.getTimestamp()))
                .toList();
    }
}

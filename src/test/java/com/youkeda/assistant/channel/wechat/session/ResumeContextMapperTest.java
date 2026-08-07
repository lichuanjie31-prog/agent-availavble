package com.youkeda.assistant.channel.wechat.session;

import com.github.wechat.ilink.sdk.core.context.ContextKey;
import com.github.wechat.ilink.sdk.core.context.ConversationContext;
import com.github.wechat.ilink.sdk.core.context.ResumeContext;
import com.github.wechat.ilink.sdk.core.login.LoginContext;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ResumeContextMapperTest {
    private final ResumeContextMapper mapper = new ResumeContextMapper();

    @Test
    void preservesLoginCursorAndConversationContext() {
        LoginContext login = new LoginContext("token", "bot-user", "bot-id", "https://base");
        ConversationContext conversation = new ConversationContext(
                new ContextKey("bot-id", "contact-id"));
        conversation.updateContextToken("context-token", 123L, 456L);
        ResumeContext source = ResumeContext.builder(login)
                .updatesCursor("cursor-1")
                .conversationContexts(Map.of("contact-id", conversation))
                .build();

        ResumeContext restored = mapper.fromSaved(mapper.toSaved(source));

        assertEquals("token", restored.getLoginContext().getBotToken());
        assertEquals("bot-id", restored.getLoginContext().getBotId());
        assertEquals("cursor-1", restored.getUpdatesCursor());
        ConversationContext restoredConversation = restored.getConversationContextMap()
                .get("contact-id");
        assertEquals("context-token", restoredConversation.getLatestContextToken());
        assertEquals(123L, restoredConversation.getSourceMessageId());
        assertEquals(456L, restoredConversation.getSourceMessageTime());
    }
}

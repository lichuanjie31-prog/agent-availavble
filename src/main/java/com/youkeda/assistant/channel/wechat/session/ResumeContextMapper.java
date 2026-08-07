package com.youkeda.assistant.channel.wechat.session;

import com.github.wechat.ilink.sdk.core.context.ContextKey;
import com.github.wechat.ilink.sdk.core.context.ConversationContext;
import com.github.wechat.ilink.sdk.core.context.ResumeContext;
import com.github.wechat.ilink.sdk.core.login.LoginContext;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class ResumeContextMapper {

    public SavedResumeContext toSaved(ResumeContext context) {
        LoginContext login = context.getLoginContext();
        var savedLogin = new SavedResumeContext.SavedLoginContext(
                login.getBotToken(), login.getUserId(), login.getBotId(), login.getBaseUrl());
        List<SavedConversationContext> conversations = context.getConversationContexts().stream()
                .filter(value -> value != null && value.getKey() != null)
                .map(value -> new SavedConversationContext(
                        value.getKey().getBotId(),
                        value.getKey().getUserId(),
                        value.getLatestContextToken(),
                        value.getSourceMessageId(),
                        value.getSourceMessageTime()))
                .toList();
        return new SavedResumeContext(savedLogin, context.getUpdatesCursor(), conversations);
    }

    public ResumeContext fromSaved(SavedResumeContext saved) {
        var login = saved.login();
        LoginContext loginContext = new LoginContext(
                login.botToken(), login.userId(), login.botId(), login.baseUrl());
        Map<String, ConversationContext> contexts = new LinkedHashMap<>();
        if (saved.conversations() != null) {
            for (SavedConversationContext item : saved.conversations()) {
                if (item == null || item.userId() == null) continue;
                ConversationContext context = new ConversationContext(
                        new ContextKey(item.botId(), item.userId()));
                context.updateContextToken(item.latestContextToken(),
                        item.sourceMessageId(), item.sourceMessageTime());
                contexts.put(item.userId(), context);
            }
        }
        return ResumeContext.builder(loginContext)
                .updatesCursor(saved.updatesCursor())
                .conversationContexts(contexts)
                .build();
    }
}

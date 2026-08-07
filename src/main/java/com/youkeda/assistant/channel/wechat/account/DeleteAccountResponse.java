package com.youkeda.assistant.channel.wechat.account;

public record DeleteAccountResponse(
        String accountId,
        boolean historyDeleted,
        int chatMessagesDeleted,
        int conversationTurnsDeleted,
        int longTermMemoriesDeleted,
        int remindersDeleted) {
}

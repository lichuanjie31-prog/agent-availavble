package com.youkeda.assistant.channel.wechat.message.model;

public record WeChatConversationKey(String accountId, String userId) {
    private static final String SEPARATOR = ":";

    public String value() {
        return accountId + SEPARATOR + userId;
    }

    public static WeChatConversationKey parse(String value) {
        int separator = value == null ? -1 : value.indexOf(SEPARATOR);
        if (separator <= 0 || separator == value.length() - 1) {
            throw new IllegalArgumentException("不是多账号微信会话标识: " + value);
        }
        return new WeChatConversationKey(
                value.substring(0, separator), value.substring(separator + 1));
    }
}

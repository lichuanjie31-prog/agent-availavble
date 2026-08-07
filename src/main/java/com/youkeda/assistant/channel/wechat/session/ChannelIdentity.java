package com.youkeda.assistant.channel.wechat.session;

/** 微信渠道标识映射后的内部身份。 */
public record ChannelIdentity(String internalUserId, String conversationId, String requestId) {
}

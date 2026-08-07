package com.youkeda.assistant.channel.wechat.message.converter;

import com.github.wechat.ilink.sdk.core.model.MessageItem;
import com.github.wechat.ilink.sdk.core.model.WeixinMessage;
import com.youkeda.assistant.channel.wechat.message.model.InboundMessage;

public interface MessageConverter {

    /**
     * 是否能处理该消息类型
     */
    boolean supports(MessageItem item);

    /**
     * 将 SDK 消息转换为 InboundMessage
     */
    InboundMessage convert(WeixinMessage message, MessageItem item);
}

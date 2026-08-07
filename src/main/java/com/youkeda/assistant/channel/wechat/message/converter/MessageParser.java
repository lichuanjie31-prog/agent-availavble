package com.youkeda.assistant.channel.wechat.message.converter;

import com.github.wechat.ilink.sdk.core.model.MessageItem;
import com.github.wechat.ilink.sdk.core.model.WeixinMessage;
import com.youkeda.assistant.channel.wechat.message.model.InboundMessage;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class MessageParser {

    private final List<MessageConverter> converters;

    public MessageParser(List<MessageConverter> converters) {
        this.converters = converters;
    }

    /**
     * 将 SDK 消息解析为 InboundMessage 列表
     */
    public List<InboundMessage> parse(WeixinMessage message) {
        List<InboundMessage> result = new ArrayList<>();
        if (message.getItem_list() == null) {
            return result;
        }

        for (MessageItem item : message.getItem_list()) {
            MessageConverter converter = findConverter(item);
            if (converter == null) {
                continue;
            }

            InboundMessage inbound = converter.convert(message, item);
            if (inbound != null) {
                result.add(inbound);
            }
        }
        return result;
    }

    private MessageConverter findConverter(MessageItem item) {
        return converters.stream()
                .filter(c -> c.supports(item))
                .findFirst()
                .orElse(null);
    }
}

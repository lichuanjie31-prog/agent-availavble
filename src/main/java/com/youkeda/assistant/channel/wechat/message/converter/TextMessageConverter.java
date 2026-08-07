package com.youkeda.assistant.channel.wechat.message.converter;

import com.github.wechat.ilink.sdk.core.model.MessageItem;
import com.github.wechat.ilink.sdk.core.model.WeixinMessage;
import com.youkeda.assistant.channel.wechat.message.model.InboundMessage;
import org.springframework.stereotype.Component;

@Component
public class TextMessageConverter implements MessageConverter {

    @Override
    public boolean supports(MessageItem item) {
        return item.getType() == 1 && item.getText_item() != null;
    }

    @Override
    public InboundMessage convert(WeixinMessage message, MessageItem item) {
        String text = item.getText_item().getText();
        if (text == null || text.isBlank()) {
            return null;
        }

        InboundMessage msg = new InboundMessage();
        msg.setType(item.getType());
        msg.setMessageId(message.getMessage_id());
        msg.setFromUserId(message.getFrom_user_id());
        msg.setText(text);
        return msg;
    }
}

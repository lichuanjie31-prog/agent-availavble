package com.youkeda.assistant.channel.wechat.message.converter;

import com.github.wechat.ilink.sdk.core.model.MessageItem;
import com.github.wechat.ilink.sdk.core.model.VoiceItem;
import com.github.wechat.ilink.sdk.core.model.WeixinMessage;
import com.youkeda.assistant.channel.wechat.message.model.InboundMessage;
import org.springframework.stereotype.Component;

@Component
public class VoiceMessageConverter implements MessageConverter {

    @Override
    public boolean supports(MessageItem item) {
        return item.getType() == 3 && item.getVoice_item() != null;
    }

    @Override
    public InboundMessage convert(WeixinMessage message, MessageItem item) {
        VoiceItem voiceItem = item.getVoice_item();
        if (voiceItem.getMedia() == null) {
            return null;
        }

        InboundMessage msg = new InboundMessage();
        msg.setType(item.getType());
        msg.setMessageId(message.getMessage_id());
        msg.setFromUserId(message.getFrom_user_id());
        msg.setVoiceItem(voiceItem);
        return msg;
    }
}

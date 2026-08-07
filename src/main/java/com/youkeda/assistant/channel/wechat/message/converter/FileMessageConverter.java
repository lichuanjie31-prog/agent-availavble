package com.youkeda.assistant.channel.wechat.message.converter;

import com.github.wechat.ilink.sdk.core.model.FileItem;
import com.github.wechat.ilink.sdk.core.model.MessageItem;
import com.github.wechat.ilink.sdk.core.model.WeixinMessage;
import com.youkeda.assistant.channel.wechat.message.model.InboundMessage;
import org.springframework.stereotype.Component;

@Component
public class FileMessageConverter implements MessageConverter {

    @Override
    public boolean supports(MessageItem item) {
        return item.getType() == 4 && item.getFile_item() != null;
    }

    @Override
    public InboundMessage convert(WeixinMessage message, MessageItem item) {
        FileItem fileItem = item.getFile_item();
        if (fileItem.getMedia() == null) {
            return null;
        }

        InboundMessage msg = new InboundMessage();
        msg.setType(item.getType());
        msg.setMessageId(message.getMessage_id());
        msg.setFromUserId(message.getFrom_user_id());
        msg.setFileItem(fileItem);
        return msg;
    }
}

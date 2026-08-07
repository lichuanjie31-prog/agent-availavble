package com.youkeda.assistant.channel.wechat.message.converter;

import com.github.wechat.ilink.sdk.core.model.CDNMedia;
import com.github.wechat.ilink.sdk.core.model.ImageItem;
import com.github.wechat.ilink.sdk.core.model.MessageItem;
import com.github.wechat.ilink.sdk.core.model.WeixinMessage;
import com.youkeda.assistant.channel.wechat.message.model.InboundMessage;
import org.springframework.stereotype.Component;

@Component
public class ImageMessageConverter implements MessageConverter {

    @Override
    public boolean supports(MessageItem item) {
        return item.getType() == 2 && item.getImage_item() != null;
    }

    @Override
    public InboundMessage convert(WeixinMessage message, MessageItem item) {
        ImageItem imageItem = item.getImage_item();
        CDNMedia cdnMedia = imageItem.getMedia();
        if (cdnMedia == null) {
            return null;
        }

        InboundMessage msg = new InboundMessage();
        msg.setType(item.getType());
        msg.setMessageId(message.getMessage_id());
        msg.setFromUserId(message.getFrom_user_id());
        msg.setImageItem(imageItem);
        msg.setEncryptQueryParam(cdnMedia.getEncrypt_query_param());
        msg.setAesKey(imageItem.getAeskey());
        return msg;
    }
}

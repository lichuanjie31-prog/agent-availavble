package com.youkeda.assistant.channel.wechat.reminder;

import com.youkeda.assistant.channel.wechat.client.WeChatClientRouter;
import com.youkeda.assistant.feature.chat.tool.reminder.Reminder;
import com.youkeda.assistant.feature.chat.tool.reminder.ReminderDeliveryPort;
import org.springframework.stereotype.Component;

/** Sends scheduled reminders through WeChat. */
@Component
public final class WeChatReminderDeliveryAdapter implements ReminderDeliveryPort {
    private final WeChatClientRouter router;

    public WeChatReminderDeliveryAdapter(WeChatClientRouter router) {
        this.router = router;
    }

    @Override
    public void send(Reminder reminder) throws Exception {
        String deliveryKey = reminder.getDeliveryKey();
        if (deliveryKey == null || deliveryKey.isBlank()) {
            throw new IllegalStateException("微信提醒缺少投递地址，请取消后重新创建提醒");
        }
        router.sendTextToConversation(deliveryKey,
                "\u23f0 \u63d0\u9192\uff1a" + reminder.getContent());
    }
}

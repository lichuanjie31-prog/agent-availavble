package com.youkeda.assistant.channel.wechat.reminder;

import com.youkeda.assistant.channel.wechat.client.WeChatClientRouter;
import com.youkeda.assistant.feature.chat.tool.reminder.Reminder;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class WeChatReminderDeliveryAdapterTest {

    @Test
    void sendsToStoredWeChatConversationKey() throws Exception {
        WeChatClientRouter router = mock(WeChatClientRouter.class);
        Reminder reminder = reminder("account-1:wechat-user");

        new WeChatReminderDeliveryAdapter(router).send(reminder);

        verify(router).sendTextToConversation("account-1:wechat-user", "⏰ 提醒：喝水");
    }

    @Test
    void rejectsLegacyReminderWithoutDeliveryKey() {
        WeChatClientRouter router = mock(WeChatClientRouter.class);

        assertThrows(IllegalStateException.class,
                () -> new WeChatReminderDeliveryAdapter(router).send(reminder(null)));
    }

    private static Reminder reminder(String deliveryKey) {
        Reminder reminder = new Reminder();
        reminder.setDeliveryKey(deliveryKey);
        reminder.setUserId("internal-user");
        reminder.setContent("喝水");
        return reminder;
    }
}

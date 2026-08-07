package com.youkeda.assistant.channel.wechat.briefing;

import com.youkeda.assistant.channel.wechat.client.WeChatClientRouter;
import com.youkeda.assistant.feature.briefing.tool.BriefingDeliveryPort;
import org.springframework.stereotype.Component;

/** Sends briefing output through the WeChat channel. */
@Component
public final class WeChatBriefingDeliveryAdapter implements BriefingDeliveryPort {
    private final WeChatClientRouter router;

    public WeChatBriefingDeliveryAdapter(WeChatClientRouter router) {
        this.router = router;
    }

    @Override
    public void deliver(String conversationId, String content) throws Exception {
        router.sendTextToConversation(conversationId, content);
    }
}

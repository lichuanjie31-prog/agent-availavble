package com.youkeda.assistant.channel.wechat.outbound;

import com.youkeda.assistant.channel.wechat.client.WeChatClientRouter;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;

class WeChatOutboundAdapterTest {

    @Test
    void sendsCompositeTextBeforeScreenshot() throws Exception {
        WeChatClientRouter clientRouter = mock(WeChatClientRouter.class);
        WeChatOutboundAdapter adapter = new WeChatOutboundAdapter(
                new WeChatResultMapper(), clientRouter);
        byte[] screenshot = {1, 2, 3};
        AgentResult result = new AgentResult.CompositeResult(List.of(
                new AgentResult.TextResult("页面已打开，请问下一步需要做什么？"),
                new AgentResult.ImageResult(screenshot, "image/png", "browser_screenshot.png")));

        assertTrue(adapter.send("account", "user", result));

        var ordered = inOrder(clientRouter);
        ordered.verify(clientRouter).sendText(
                "account", "user", "页面已打开，请问下一步需要做什么？");
        ordered.verify(clientRouter).sendImage(
                "account", "user", screenshot, "browser_screenshot.png", "");
    }
}

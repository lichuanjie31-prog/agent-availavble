package com.youkeda.assistant.infrastructure.mcp.browser.delivery;

import com.youkeda.assistant.channel.wechat.message.model.InboundMessage;
import com.youkeda.assistant.channel.wechat.session.WeChatIdentityMapper;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BrowserScreenshotDeliveryAspectTest {

    @Test
    void preservesModelTextAndAppendsLatestScreenshot() throws Throwable {
        BrowserScreenshotStore store = new BrowserScreenshotStore();
        WeChatIdentityMapper identityMapper = new WeChatIdentityMapper("salt");
        BrowserScreenshotDeliveryAspect aspect =
                new BrowserScreenshotDeliveryAspect(store, identityMapper);
        InboundMessage message = new InboundMessage();
        message.setAccountId("account");
        message.setFromUserId("user");
        message.setMessageId(1L);
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        when(joinPoint.getArgs()).thenReturn(new Object[]{message});
        when(joinPoint.proceed()).thenReturn(new AgentResult.TextResult("done"));
        byte[] screenshot = {9, 8};
        var identity = identityMapper.map(message);
        String memoryKey = identity.internalUserId() + ":" + identity.conversationId();
        store.save(memoryKey, screenshot, "click video");

        var composite = assertInstanceOf(AgentResult.CompositeResult.class,
                aspect.deliverLatestScreenshot(joinPoint));
        var text = assertInstanceOf(AgentResult.TextResult.class, composite.results().get(0));
        var image = assertInstanceOf(AgentResult.ImageResult.class, composite.results().get(1));

        assertTrue(text.text().contains("done"));
        assertArrayEquals(screenshot, image.bytes());
        assertTrue(store.take(memoryKey).isEmpty());
    }
}

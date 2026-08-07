package com.youkeda.assistant.infrastructure.mcp.browser.delivery;

import java.util.List;

import com.youkeda.assistant.channel.wechat.message.model.InboundMessage;
import com.youkeda.assistant.channel.wechat.session.WeChatIdentityMapper;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

@Aspect
@Component
public final class BrowserScreenshotDeliveryAspect {
    private final BrowserScreenshotStore screenshotStore;
    private final WeChatIdentityMapper identityMapper;

    public BrowserScreenshotDeliveryAspect(
            BrowserScreenshotStore screenshotStore, WeChatIdentityMapper identityMapper) {
        this.screenshotStore = screenshotStore;
        this.identityMapper = identityMapper;
    }

    @Around("execution(* com.youkeda.assistant.channel.wechat.processor.AgentMessageProcessor.process(..))")
    public Object deliverLatestScreenshot(ProceedingJoinPoint joinPoint) throws Throwable {
        InboundMessage message = inboundMessage(joinPoint.getArgs());
        if (message == null) {
            return joinPoint.proceed();
        }
        var identity = identityMapper.map(message);
        String conversationKey = identity.internalUserId() + ":" + identity.conversationId();
        Object result;
        try {
            result = joinPoint.proceed();
        } catch (Throwable error) {
            screenshotStore.clear(conversationKey);
            throw error;
        }
        return screenshotStore.take(conversationKey)
                .<Object>map(screenshot -> new AgentResult.CompositeResult(List.of(
                        (AgentResult) result,
                        new AgentResult.ImageResult(
                                screenshot.bytes(), "image/png", "browser_screenshot.png"))))
                .orElse(result);
    }

    private static InboundMessage inboundMessage(Object[] arguments) {
        for (Object argument : arguments) {
            if (argument instanceof InboundMessage message) {
                return message;
            }
        }
        return null;
    }
}

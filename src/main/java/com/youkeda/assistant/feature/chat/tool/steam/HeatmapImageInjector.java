package com.youkeda.assistant.feature.chat.tool.steam;

import com.youkeda.assistant.platform.agent.model.AgentResult;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

/**
 * AOP 切面：拦截 AgentMessageProcessor.process()，将 SteamTool 热点图图片注入响应。
 * <p>
 * SteamTool 的热点图方法生成 PNG 后存入 {@link ImageBytesHolder}，
 * 此切面在消息处理完成后检查是否有待发送图片，有则替换为图片响应。
 * <p>
 * 全部代码在 tool/steam 包内，不修改 AgentMessageProcessor 等类。
 */
@Aspect
@Component
public class HeatmapImageInjector {

    /**
     * 环绕 AgentMessageProcessor.process()，在正常处理后注入热点图图片。
     */
    @Around("execution(* com.youkeda.assistant.channel.wechat.processor.AgentMessageProcessor.process(..))")
    public Object injectHeatmapImage(ProceedingJoinPoint pjp) throws Throwable {
        AgentResult result = (AgentResult) pjp.proceed();
        // 已有图片（如图片生成功能）则不覆盖
        if (result instanceof AgentResult.ImageResult) return result;

        // 检查是否有 SteamTool 生成的图片
        byte[] imageBytes = ImageBytesHolder.getAndClear();
        if (imageBytes != null) {
            return new AgentResult.ImageResult(imageBytes, "image/png", "steam-heatmap.png");
        }
        return result;
    }
}

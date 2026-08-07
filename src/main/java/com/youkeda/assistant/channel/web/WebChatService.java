package com.youkeda.assistant.channel.web;

import com.youkeda.assistant.channel.web.task.WebUsageService;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import com.youkeda.assistant.platform.agent.model.RunContext;
import com.youkeda.assistant.platform.agent.runtime.AgentGateway;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** 将 Web 请求映射到渠道无关的 AgentGateway。 */
@Service
public final class WebChatService {
    private final AgentGateway agentGateway;
    private final WebUsageService usageService;

    public WebChatService(AgentGateway agentGateway, WebUsageService usageService) {
        this.agentGateway = agentGateway;
        this.usageService = usageService;
    }

    /** 处理 Web 聊天请求，使用 {@link WebPrincipal#ownerId()} 作为身份标识。 */
    public WebChatResponse chat(WebChatRequest request, WebPrincipal principal) {
        usageService.checkAndConsume(principal);
        String conversationId = valueOrNew(request.conversationId(), "web-conversation-");
        String userId = principal.ownerId();
        AgentRequest agentRequest = new AgentRequest(WebChatController.requestId(), conversationId, userId,
                new AgentRequest.TextContent(request.message()), Map.of("channel", "web"),
                new RunContext("web-run-" + UUID.randomUUID(), conversationId, Instant.now(), Map.of("channel", "web")));
        return toResponse(conversationId, agentGateway.execute(agentRequest));
    }

    private static WebChatResponse toResponse(String conversationId, AgentResult result) {
        if (result instanceof AgentResult.TextResult text) return WebChatResponse.text(conversationId, text.text());
        if (result instanceof AgentResult.ErrorResult error) return new WebChatResponse(conversationId, null, error.safeMessage());
        return WebChatResponse.text(conversationId, "当前响应类型暂不支持网页展示");
    }

    private static String valueOrNew(String value, String prefix) {
        return value == null || value.isBlank() ? prefix + UUID.randomUUID() : value;
    }
}

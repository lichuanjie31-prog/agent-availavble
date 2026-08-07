package com.youkeda.assistant.channel.web.stream;

import com.youkeda.assistant.channel.web.WebChatRequest;
import com.youkeda.assistant.channel.web.WebPrincipal;
import com.youkeda.assistant.channel.web.attachment.WebAttachmentService;
import com.youkeda.assistant.channel.web.message.WebMessageService;
import com.youkeda.assistant.infrastructure.qwen.service.ImageUnderstandingService;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import com.youkeda.assistant.platform.agent.model.RunContext;
import com.youkeda.assistant.platform.agent.runtime.AgentGateway;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

@Service
public class WebAgentStreamService {

    private static final Logger log = LoggerFactory.getLogger(WebAgentStreamService.class);
    private static final int CHUNK_SIZE = 20;
    private static final long CHUNK_DELAY_MS = 30;

    private final AgentGateway gateway;
    private final WebMessageService messages;
    private final WebAttachmentService attachments;
    private final ImageUnderstandingService imageUnderstanding;
    private final long sseTimeoutMillis;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    @Autowired
    public WebAgentStreamService(AgentGateway gateway, WebMessageService messages,
                                 WebAttachmentService attachments,
                                 ImageUnderstandingService imageUnderstanding,
                                 @Value("${web.sse.timeout-seconds:120}") long sseTimeoutSeconds) {
        this.gateway = gateway;
        this.messages = messages;
        this.attachments = attachments;
        this.imageUnderstanding = imageUnderstanding;
        this.sseTimeoutMillis = sseTimeoutSeconds * 1000;
    }

    /** 测试用构造函数，默认 120 秒超时。 */
    WebAgentStreamService(AgentGateway gateway, WebMessageService messages,
                          WebAttachmentService attachments,
                          ImageUnderstandingService imageUnderstanding) {
        this(gateway, messages, attachments, imageUnderstanding, 120L);
    }

    public SseEmitter stream(WebChatRequest request, WebPrincipal principal) {
        SseEmitter emitter = new SseEmitter(sseTimeoutMillis);
        executor.submit(() -> {
            WebPrincipal.bind(principal);
            try {
                run(request, principal, event -> send(emitter, event));
                emitter.complete();
            } catch (RuntimeException error) {
                emitter.completeWithError(error);
            } finally {
                WebPrincipal.unbind();
            }
        });
        return emitter;
    }

    public void run(WebChatRequest request, WebPrincipal principal,
                    Consumer<WebStreamEvent> sink) {
        try {
            validate(request);
            long conversationId = Long.parseLong(request.conversationId());
            WebMessageService.Reservation reservation = messages.reserve(
                    principal.ownerId(), conversationId,
                    request.clientMessageId(), reserveContent(request));
            String messageId = String.valueOf(reservation.message().id());
            sink.accept(event("message.started", "messageId", messageId));
            if (!reservation.created()) {
                sink.accept(completed(messageId, request.conversationId(), true));
                return;
            }

            sink.accept(status("UNDERSTANDING", "正在理解问题"));
            sink.accept(status("PROCESSING", "正在处理请求"));
            List<String> imageDataUris = attachments.imageDataUris(
                    principal.ownerId(), conversationId, request.attachmentIds());
            AgentResult result;
            if (imageDataUris.isEmpty()) {
                result = gateway.execute(toAgentRequest(request, principal));
            } else {
                result = handleImages(request, principal, conversationId, imageDataUris);
            }
            emitResult(result, messageId, request.conversationId(), sink);
        } catch (NumberFormatException invalidConversation) {
            log.warn("会话标识无效: {}", request.conversationId());
            sink.accept(failed("INVALID_CONVERSATION", "会话标识无效"));
        } catch (IllegalArgumentException invalidRequest) {
            log.warn("请求参数无效: {}", invalidRequest.getMessage());
            sink.accept(failed("INVALID_INPUT", invalidRequest.getMessage()));
        } catch (RuntimeException error) {
            log.error("SSE 流处理失败", error);
            sink.accept(failed("INTERNAL_ERROR", "请求处理失败，请重试"));
        }
    }

    /**
     * 多模态路由：
     * <ul>
     *   <li>有文字 + 图片 → 两阶段：先由视觉模型解析图片得到描述，再与用户文字合并后交给 Agent；</li>
     *   <li>无文字 + 图片 → 一阶段：直接让视觉模型看图生成回答。</li>
     * </ul>
     */
    private AgentResult handleImages(WebChatRequest request, WebPrincipal principal,
                                     long conversationId, List<String> imageDataUris) {
        boolean hasText = request.message() != null && !request.message().isBlank();
        if (!hasText) {
            String answer = imageUnderstanding.understand(imageDataUris.getFirst());
            return new AgentResult.TextResult(answer);
        }
        List<String> analyses = imageDataUris.stream()
                .map(imageUnderstanding::understand)
                .toList();
        String imageContext = String.join("\n\n", analyses);
        String merged = "图片解析结果：\n" + imageContext + "\n\n用户请求：\n" + request.message();
        AgentRequest agentRequest = toAgentRequest(request, principal, merged);
        return gateway.execute(agentRequest);
    }

    /** 纯图片消息在历史中展示为 [图片] 占位符。 */
    private static String reserveContent(WebChatRequest request) {
        boolean hasText = request.message() != null && !request.message().isBlank();
        return hasText ? request.message() : "[图片]";
    }

    private AgentRequest toAgentRequest(WebChatRequest request, WebPrincipal principal) {
        return toAgentRequest(request, principal, request.message());
    }

    private AgentRequest toAgentRequest(WebChatRequest request, WebPrincipal principal,
                                        String userText) {
        String requestId = "web-" + UUID.randomUUID();
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put("channel", "web");
        attributes.put("clientMessageId", request.clientMessageId());
        attributes.put("attachmentIds", request.attachmentIds());
        RunContext context = new RunContext("web-run-" + UUID.randomUUID(),
                request.conversationId(), Instant.now(), Map.of("channel", "web"));
        long conversationId = Long.parseLong(request.conversationId());
        // 文档附件作为文档上下文注入；图片已由视觉模型解析并合并进 userText，不重复注入
        List<String> documentIds = attachments.nonImageAttachmentIds(
                principal.ownerId(), conversationId, request.attachmentIds());
        List<AgentRequest.DocumentContent> documents = attachments.contextParts(
                principal.ownerId(), conversationId, documentIds);
        AgentRequest.MessageContent content = documents.isEmpty()
                ? new AgentRequest.TextContent(userText)
                : new AgentRequest.CompositeContent(userText,
                new ArrayList<>(documents));
        return new AgentRequest(requestId, request.conversationId(), principal.ownerId(),
                content, attributes, context);
    }

    private void emitResult(AgentResult result, String messageId, String conversationId,
                            Consumer<WebStreamEvent> sink) {
        if (result instanceof AgentResult.ErrorResult error) {
            sink.accept(failed(error.code().name(), error.safeMessage()));
            return;
        }
        String text = displayText(result);
        if (text == null) {
            sink.accept(failed("UNSUPPORTED_CONTENT", "当前响应类型暂不支持网页展示"));
            return;
        }
        for (String chunk : chunks(text)) {
            sink.accept(event("message.delta", "content", chunk));
            if (CHUNK_DELAY_MS > 0) {
                try {
                    Thread.sleep(CHUNK_DELAY_MS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
        sink.accept(completed(messageId, conversationId, false));
    }

    private static String displayText(AgentResult result) {
        if (result instanceof AgentResult.TextResult text) return text.text();
        if (result instanceof AgentResult.MissingInformationResult missing) return missing.prompt();
        if (result instanceof AgentResult.PendingApprovalResult approval) return approval.prompt();
        if (result instanceof AgentResult.NoReplyResult) return "";
        if (result instanceof AgentResult.CompositeResult composite) {
            List<String> values = new ArrayList<>();
            for (AgentResult item : composite.results()) {
                String value = displayText(item);
                if (value != null && !value.isBlank()) values.add(value);
            }
            return values.isEmpty() ? null : String.join("\n\n", values);
        }
        return null;
    }

    private static List<String> chunks(String text) {
        if (text.isEmpty()) return List.of("");
        List<String> chunks = new ArrayList<>();
        for (int start = 0; start < text.length(); start += CHUNK_SIZE) {
            chunks.add(text.substring(start, Math.min(text.length(), start + CHUNK_SIZE)));
        }
        return chunks;
    }

    private static void validate(WebChatRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求不能为空");
        }
        boolean hasText = request.message() != null && !request.message().isBlank();
        boolean hasAttachments = request.attachmentIds() != null
                && !request.attachmentIds().isEmpty();
        if (!hasText && !hasAttachments) {
            throw new IllegalArgumentException("消息不能为空");
        }
        if (request.conversationId() == null || request.conversationId().isBlank()) {
            throw new IllegalArgumentException("会话不能为空");
        }
        if (request.clientMessageId() == null || request.clientMessageId().isBlank()) {
            throw new IllegalArgumentException("clientMessageId 不能为空");
        }
    }

    private static WebStreamEvent status(String status, String label) {
        return new WebStreamEvent("agent.status", Map.of("status", status, "label", label));
    }

    private static WebStreamEvent completed(String messageId, String conversationId,
                                            boolean duplicate) {
        return new WebStreamEvent("message.completed", Map.of(
                "messageId", messageId,
                "conversationId", conversationId,
                "duplicate", duplicate));
    }

    private static WebStreamEvent failed(String code, String message) {
        return new WebStreamEvent("message.failed", Map.of(
                "code", code, "message", message == null ? "请求处理失败" : message));
    }

    private static WebStreamEvent event(String type, String key, Object value) {
        return new WebStreamEvent(type, Map.of(key, value));
    }

    private static void send(SseEmitter emitter, WebStreamEvent event) {
        try {
            emitter.send(SseEmitter.event().name(event.type()).data(event.data()));
        } catch (IOException error) {
            throw new IllegalStateException("SSE 连接写入失败", error);
        }
    }

    @PreDestroy
    void close() {
        executor.close();
    }
}

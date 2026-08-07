package com.youkeda.assistant.channel.web.stream;

import com.youkeda.assistant.channel.web.WebChatRequest;
import com.youkeda.assistant.channel.web.WebPrincipal;
import com.youkeda.assistant.channel.web.attachment.WebAttachmentService;
import com.youkeda.assistant.channel.web.message.WebMessage;
import com.youkeda.assistant.channel.web.message.WebMessageService;
import com.youkeda.assistant.infrastructure.qwen.service.ImageUnderstandingService;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import com.youkeda.assistant.platform.agent.runtime.AgentGateway;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WebAgentStreamServiceTest {

    @Test
    void emitsStartedStatusDeltasAndCompletedInOrder() {
        AgentGateway gateway = request -> new AgentResult.TextResult("streamed answer");
        WebMessageService messages = mock(WebMessageService.class);
        WebAttachmentService attachments = mock(WebAttachmentService.class);
        ImageUnderstandingService vision = mock(ImageUnderstandingService.class);
        when(messages.reserve("user-1", 7L, "client-1", "hello"))
                .thenReturn(new WebMessageService.Reservation(
                        message(31L, "hello"), true));
        WebAgentStreamService service =
                new WebAgentStreamService(gateway, messages, attachments, vision);
        List<WebStreamEvent> events = new ArrayList<>();

        service.run(request("client-1"), principal(), events::add);

        assertThat(events).extracting(WebStreamEvent::type).containsExactly(
                "message.started", "agent.status", "agent.status",
                "message.delta", "message.completed");
        assertThat(events.get(3).data()).containsEntry("content", "streamed answer");
        assertThat(events.get(4).data()).containsEntry("conversationId", "7");
    }

    @Test
    void emitsSafeFailureForAgentError() {
        AgentGateway gateway = request -> new AgentResult.ErrorResult(
                AgentResult.ErrorCode.TIMEOUT, "处理超时，请重试", true);
        WebMessageService messages = mock(WebMessageService.class);
        WebAttachmentService attachments = mock(WebAttachmentService.class);
        ImageUnderstandingService vision = mock(ImageUnderstandingService.class);
        when(messages.reserve("user-1", 7L, "client-1", "hello"))
                .thenReturn(new WebMessageService.Reservation(
                        message(31L, "hello"), true));
        WebAgentStreamService service =
                new WebAgentStreamService(gateway, messages, attachments, vision);
        List<WebStreamEvent> events = new ArrayList<>();

        service.run(request("client-1"), principal(), events::add);

        WebStreamEvent failed = events.getLast();
        assertThat(failed.type()).isEqualTo("message.failed");
        assertThat(failed.data()).containsEntry("code", "TIMEOUT")
                .containsEntry("message", "处理超时，请重试");
    }

    @Test
    void duplicateClientMessageCompletesWithoutCallingAgentAgain() {
        AgentGateway gateway = mock(AgentGateway.class);
        WebMessageService messages = mock(WebMessageService.class);
        WebAttachmentService attachments = mock(WebAttachmentService.class);
        ImageUnderstandingService vision = mock(ImageUnderstandingService.class);
        when(messages.reserve("user-1", 7L, "client-1", "hello"))
                .thenReturn(new WebMessageService.Reservation(
                        message(31L, "hello"), false));
        WebAgentStreamService service =
                new WebAgentStreamService(gateway, messages, attachments, vision);
        List<WebStreamEvent> events = new ArrayList<>();

        service.run(request("client-1"), principal(), events::add);

        assertThat(events).extracting(WebStreamEvent::type)
                .containsExactly("message.started", "message.completed");
        assertThat(events.getLast().data()).containsEntry("duplicate", true);
        verify(gateway, never()).execute(org.mockito.ArgumentMatchers.any(AgentRequest.class));
    }

    @Test
    void includesReadyAttachmentsInCompositeAgentContent() {
        List<AgentRequest> received = new ArrayList<>();
        AgentGateway gateway = request -> {
            received.add(request);
            return new AgentResult.TextResult("answer");
        };
        WebMessageService messages = mock(WebMessageService.class);
        WebAttachmentService attachments = mock(WebAttachmentService.class);
        ImageUnderstandingService vision = mock(ImageUnderstandingService.class);
        when(messages.reserve("user-1", 7L, "client-1", "hello"))
                .thenReturn(new WebMessageService.Reservation(message(31L, "hello"), true));
        when(attachments.nonImageAttachmentIds("user-1", 7L, List.of("41")))
                .thenReturn(List.of("41"));
        when(attachments.contextParts("user-1", 7L, List.of("41")))
                .thenReturn(List.of(new AgentRequest.DocumentContent(
                        "document body", "attachment:41", "brief.md", "text/markdown")));
        WebAgentStreamService service =
                new WebAgentStreamService(gateway, messages, attachments, vision);

        service.run(new WebChatRequest("hello", "7", "browser-user",
                List.of("41"), "client-1"), principal(), event -> { });

        assertThat(received).hasSize(1);
        assertThat(received.getFirst().content()).isInstanceOf(AgentRequest.CompositeContent.class);
        AgentRequest.CompositeContent content =
                (AgentRequest.CompositeContent) received.getFirst().content();
        assertThat(content.text()).isEqualTo("hello");
        assertThat(content.parts()).singleElement()
                .isInstanceOf(AgentRequest.DocumentContent.class);
        verify(attachments).contextParts("user-1", 7L, List.of("41"));
    }

    @Test
    void imageWithTextMergesVisionAnalysisAndDelegatesToAgent() {
        List<AgentRequest> received = new ArrayList<>();
        AgentGateway gateway = request -> {
            received.add(request);
            return new AgentResult.TextResult("answer");
        };
        WebMessageService messages = mock(WebMessageService.class);
        WebAttachmentService attachments = mock(WebAttachmentService.class);
        ImageUnderstandingService vision = mock(ImageUnderstandingService.class);
        when(messages.reserve("user-1", 7L, "client-1", "描述这张图"))
                .thenReturn(new WebMessageService.Reservation(message(31L, "描述这张图"), true));
        when(attachments.imageDataUris("user-1", 7L, List.of("51")))
                .thenReturn(List.of("data:image/png;base64,AAA="));
        when(vision.understand("data:image/png;base64,AAA="))
                .thenReturn("画面中有一棵松树");
        WebAgentStreamService service =
                new WebAgentStreamService(gateway, messages, attachments, vision);

        service.run(new WebChatRequest("描述这张图", "7", "browser-user",
                List.of("51"), "client-1"), principal(), event -> { });

        assertThat(received).hasSize(1);
        AgentRequest request = received.getFirst();
        assertThat(request.content()).isInstanceOf(AgentRequest.TextContent.class);
        assertThat(request.text()).contains("图片解析结果")
                .contains("画面中有一棵松树")
                .contains("描述这张图");
    }

    @Test
    void imageWithoutTextAnswersDirectlyViaVisionWithoutAgent() {
        AgentGateway gateway = mock(AgentGateway.class);
        WebMessageService messages = mock(WebMessageService.class);
        WebAttachmentService attachments = mock(WebAttachmentService.class);
        ImageUnderstandingService vision = mock(ImageUnderstandingService.class);
        when(messages.reserve("user-1", 7L, "client-1", "[图片]"))
                .thenReturn(new WebMessageService.Reservation(message(31L, "[图片]"), true));
        when(attachments.imageDataUris("user-1", 7L, List.of("51")))
                .thenReturn(List.of("data:image/png;base64,AAA="));
        when(vision.understand("data:image/png;base64,AAA="))
                .thenReturn("这是一张松树照片");
        WebAgentStreamService service =
                new WebAgentStreamService(gateway, messages, attachments, vision);
        List<WebStreamEvent> events = new ArrayList<>();

        service.run(new WebChatRequest("", "7", "browser-user",
                List.of("51"), "client-1"), principal(), events::add);

        assertThat(events).extracting(WebStreamEvent::type)
                .contains("message.delta", "message.completed");
        assertThat(events.stream().filter(event -> event.type().equals("message.delta"))
                .map(event -> event.data().get("content")).toList())
                .contains("这是一张松树照片");
        verify(gateway, never()).execute(org.mockito.ArgumentMatchers.any(AgentRequest.class));
    }

    private static WebChatRequest request(String clientMessageId) {
        return new WebChatRequest("hello", "7", "browser-user",
                List.of(), clientMessageId);
    }

    private static WebPrincipal principal() {
        return new WebPrincipal(WebPrincipal.USER, "user-1");
    }

    private static WebMessage message(long id, String content) {
        return new WebMessage(id, "USER", content, "COMPLETED",
                LocalDateTime.of(2026, 8, 3, 10, 0));
    }
}

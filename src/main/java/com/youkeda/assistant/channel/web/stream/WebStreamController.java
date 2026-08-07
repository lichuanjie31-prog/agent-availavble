package com.youkeda.assistant.channel.web.stream;

import com.youkeda.assistant.channel.web.WebChatRequest;
import com.youkeda.assistant.channel.web.WebPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
public final class WebStreamController {

    private static final Logger log = LoggerFactory.getLogger(WebStreamController.class);

    private final WebAgentStreamService service;

    public WebStreamController(WebAgentStreamService service) {
        this.service = service;
    }

    @PostMapping(path = "/api/web/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestBody WebChatRequest request,
                             HttpServletRequest httpRequest) {
        String userId = httpRequest.getHeader("X-Web-User-Id");
        log.info("SSE 入口: conversationId={}, userId={}, message={}",
                request.conversationId(), userId,
                request.message() == null ? null : request.message().length() + " chars");
        WebPrincipal principal = WebPrincipal.resolve(userId);
        WebPrincipal.bind(principal);
        try {
            return service.stream(request, principal);
        } finally {
            WebPrincipal.unbind();
        }
    }
}

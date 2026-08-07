package com.youkeda.assistant.channel.web;

import com.youkeda.assistant.channel.web.task.WebAnonymousMigrationService;

import java.util.UUID;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 本地 Web 聊天渠道的 HTTP 入口。 */
@RestController
@RequestMapping("/api/web/chat")
public final class WebChatController {

    private static final Logger log = LoggerFactory.getLogger(WebChatController.class);
    private final WebChatService chatService;
    private final WebChatHistoryService historyService;
    private final WebResourceAccessService accessService;
    private final WebAnonymousMigrationService migrationService;

    public WebChatController(WebChatService chatService,
                             WebChatHistoryService historyService,
                             WebResourceAccessService accessService,
                             WebAnonymousMigrationService migrationService) {
        this.chatService = chatService;
        this.historyService = historyService;
        this.accessService = accessService;
        this.migrationService = migrationService;
    }

    @PostMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<WebChatResponse> chat(@RequestBody WebChatRequest request) {
        log.info("JSON 入口: conversationId={}, userId={}, message={}",
                request == null ? null : request.conversationId(),
                request == null ? null : request.userId(),
                request == null || request.message() == null ? null : request.message().length() + " chars");
        if (request == null || request.message() == null || request.message().isBlank()) {
            return ResponseEntity.badRequest().body(WebChatResponse.error("消息不能为空"));
        }
        WebPrincipal principal = WebPrincipal.resolve(request.userId());
        WebPrincipal.bind(principal);
        try {
            triggerMigrationIfNeeded(principal, request.userId());
            return ResponseEntity.ok(chatService.chat(request, principal));
        } finally {
            WebPrincipal.unbind();
        }
    }

    @GetMapping("/history")
    public ResponseEntity<List<WebChatHistoryMessage>> history(
            @RequestParam String userId, @RequestParam String conversationId) {
        if (userId.isBlank() || conversationId.isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        WebPrincipal principal = WebPrincipal.resolve(userId);
        WebPrincipal.bind(principal);
        try {
            // 注意：匿名用户通过 userId 参数自证身份，无法阻止跨用户访问。
            // 真正的隔离依赖 Task 2 引入的会话级 token 或后续的用户认证。
            accessService.requireOwner(userId);
            return ResponseEntity.ok(historyService.find(userId, conversationId));
        } finally {
            WebPrincipal.unbind();
        }
    }

    @ExceptionHandler(WebResourceAccessException.class)
    ResponseEntity<ProblemDetail> handleAccessException(WebResourceAccessException ex) {
        HttpStatus status = WebResourceAccessService.WEB_AUTH_REQUIRED.equals(ex.errorCode())
                ? HttpStatus.UNAUTHORIZED : HttpStatus.FORBIDDEN;
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, ex.getMessage());
        problem.setProperty("errorCode", ex.errorCode());
        return ResponseEntity.status(status).body(problem);
    }

    static String requestId() { return "web-" + UUID.randomUUID(); }

    private void triggerMigrationIfNeeded(WebPrincipal principal, String browserUserId) {
        if (!WebPrincipal.USER.equals(principal.type())) return;
        if (browserUserId == null || browserUserId.isBlank()) return;
        if (browserUserId.equals(principal.ownerId())) return;
        migrationService.migrate(browserUserId, principal.ownerId());
    }
}

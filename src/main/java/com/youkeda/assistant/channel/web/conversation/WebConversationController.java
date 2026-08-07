package com.youkeda.assistant.channel.web.conversation;

import com.youkeda.assistant.channel.web.WebPrincipal;
import com.youkeda.assistant.channel.web.WebResourceAccessException;
import com.youkeda.assistant.channel.web.WebResourceAccessService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Web 工作台会话 API。
 *
 * <p>客户端通过 {@code X-Web-User-Id} HTTP 头传入浏览器用户标识。
 * 已登录用户自动使用 Spring Security 当前用户名，头被忽略。
 * 未登录用户使用头中的值，若为空则自动生成匿名标识。
 */
@RestController
@RequestMapping("/api/web/conversations")
public final class WebConversationController {

    private final WebConversationService service;
    private final WebResourceAccessService accessService;

    public WebConversationController(WebConversationService service,
                                      WebResourceAccessService accessService) {
        this.service = service;
        this.accessService = accessService;
    }

    /** 分页列出当前用户的会话。 */
    @GetMapping
    public ResponseEntity<WebConversationResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "") String keyword,
            HttpServletRequest request) {
        if (page < 0) return ResponseEntity.badRequest().build();
        if (size < 1 || size > 100) return ResponseEntity.badRequest().build();
        WebPrincipal principal = WebPrincipal.resolve(request.getHeader("X-Web-User-Id"));
        WebPrincipal.bind(principal);
        try {
            return ResponseEntity.ok(service.list(principal.ownerId(), page, size, keyword));
        } finally {
            WebPrincipal.unbind();
        }
    }

    /** 创建新会话。 */
    @PostMapping
    public ResponseEntity<WebConversationResponse> create(
            @RequestBody CreateRequest body, HttpServletRequest request) {
        String title = body != null ? body.title() : null;
        if (title == null || title.isBlank()) return ResponseEntity.badRequest().build();
        WebPrincipal principal = WebPrincipal.resolve(request.getHeader("X-Web-User-Id"));
        WebPrincipal.bind(principal);
        try {
            return ResponseEntity.ok(service.create(principal.ownerId(), title));
        } finally {
            WebPrincipal.unbind();
        }
    }

    /** 重命名会话。 */
    @PatchMapping("/{id}")
    public ResponseEntity<WebConversationResponse> rename(
            @PathVariable long id, @RequestBody RenameRequest body,
            HttpServletRequest request) {
        String title = body != null ? body.title() : null;
        if (title == null || title.isBlank()) return ResponseEntity.badRequest().build();
        WebPrincipal principal = WebPrincipal.resolve(request.getHeader("X-Web-User-Id"));
        WebPrincipal.bind(principal);
        try {
            return ResponseEntity.ok(service.rename(principal.ownerId(), id, title));
        } finally {
            WebPrincipal.unbind();
        }
    }

    /** 删除会话（软删除，幂等）。 */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id,
                                       HttpServletRequest request) {
        WebPrincipal principal = WebPrincipal.resolve(request.getHeader("X-Web-User-Id"));
        WebPrincipal.bind(principal);
        try {
            service.delete(principal.ownerId(), id);
            return ResponseEntity.ok().build();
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

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> handleBadArgument(IllegalArgumentException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(problem);
    }

    record CreateRequest(String title) {}
    record RenameRequest(String title) {}
}

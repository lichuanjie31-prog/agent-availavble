package com.youkeda.assistant.channel.web.message;

import com.youkeda.assistant.channel.web.WebPrincipal;
import com.youkeda.assistant.channel.web.WebResourceAccessException;
import com.youkeda.assistant.channel.web.WebResourceAccessService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/web/conversations/{conversationId}/messages")
public final class WebMessageController {

    private final WebMessageService service;

    public WebMessageController(WebMessageService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<WebMessageResponse> history(
            @PathVariable long conversationId,
            @RequestParam(required = false) Long cursor,
            @RequestParam(defaultValue = "50") int limit,
            HttpServletRequest request) {
        WebPrincipal principal = WebPrincipal.resolve(request.getHeader("X-Web-User-Id"));
        WebPrincipal.bind(principal);
        try {
            return ResponseEntity.ok(service.history(
                    principal.ownerId(), conversationId, cursor, limit));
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
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, ex.getMessage());
        return ResponseEntity.badRequest().body(problem);
    }
}

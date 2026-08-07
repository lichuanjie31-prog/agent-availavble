package com.youkeda.assistant.channel.web.attachment;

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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/web/conversations/{conversationId}/attachments")
public final class WebAttachmentController {

    private final WebAttachmentService service;

    public WebAttachmentController(WebAttachmentService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<WebAttachmentResponse> upload(
            @PathVariable long conversationId,
            @RequestParam("file") MultipartFile file,
            HttpServletRequest request) {
        WebPrincipal principal = bind(request);
        try {
            return ResponseEntity.ok(service.upload(
                    principal.ownerId(), conversationId, file));
        } finally {
            WebPrincipal.unbind();
        }
    }

    @GetMapping
    public ResponseEntity<List<WebAttachmentResponse>> list(
            @PathVariable long conversationId, HttpServletRequest request) {
        WebPrincipal principal = bind(request);
        try {
            return ResponseEntity.ok(service.list(principal.ownerId(), conversationId));
        } finally {
            WebPrincipal.unbind();
        }
    }

    @DeleteMapping("/{attachmentId}")
    public ResponseEntity<Void> delete(
            @PathVariable long conversationId,
            @PathVariable long attachmentId,
            HttpServletRequest request) {
        WebPrincipal principal = bind(request);
        try {
            service.delete(principal.ownerId(), conversationId, attachmentId);
            return ResponseEntity.noContent().build();
        } finally {
            WebPrincipal.unbind();
        }
    }

    private static WebPrincipal bind(HttpServletRequest request) {
        WebPrincipal principal = WebPrincipal.resolve(request.getHeader("X-Web-User-Id"));
        WebPrincipal.bind(principal);
        return principal;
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
        return ResponseEntity.badRequest().body(
                ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage()));
    }
}

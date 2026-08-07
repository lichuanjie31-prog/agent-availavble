package com.youkeda.assistant.infrastructure.http.note;

import com.youkeda.assistant.infrastructure.mcp.notion.oauth.NotionOAuthService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/note-connections/notion")
public final class NotionOAuthController {
    private static final Logger log = LoggerFactory.getLogger(NotionOAuthController.class);
    private final NotionOAuthService service;

    public NotionOAuthController(NotionOAuthService service) {
        this.service = service;
    }

    @GetMapping(value = "/callback", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> callback(@RequestParam(required = false) String code,
                                           @RequestParam(required = false) String state,
                                           @RequestParam(required = false) String error) {
        if (error != null || code == null || state == null) {
            return ResponseEntity.badRequest().body(page("Notion 连接未完成",
                    "授权被取消或请求参数不完整，请回到微信重试。"));
        }
        try {
            service.completeAuthorization(state, code);
            return ResponseEntity.ok(page("Notion 连接成功",
                    "现在可以关闭此页面，回到微信发送“保存笔记”。"));
        } catch (RuntimeException failure) {
            log.warn("Notion OAuth callback failed", failure);
            return ResponseEntity.badRequest().body(page("Notion 连接失败",
                    "连接请求已失效，请回到微信重新发送“连接 Notion”。"));
        }
    }

    private static String page(String title, String message) {
        return """
                <!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
                <meta name="viewport" content="width=device-width,initial-scale=1">
                <title>%s</title></head><body style="font-family:sans-serif;max-width:640px;margin:80px auto;padding:24px">
                <h1>%s</h1><p>%s</p></body></html>
                """.formatted(title, title, message);
    }
}

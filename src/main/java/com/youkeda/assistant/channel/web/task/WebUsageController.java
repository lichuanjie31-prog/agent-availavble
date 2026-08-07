package com.youkeda.assistant.channel.web.task;

import com.youkeda.assistant.channel.web.WebPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Web 工作台额度查询端点。 */
@RestController
@RequestMapping("/api/web/usage")
public class WebUsageController {

    private final WebUsageService usageService;

    public WebUsageController(WebUsageService usageService) {
        this.usageService = usageService;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<WebUsageService.UsageSnapshot> usage(HttpServletRequest request) {
        // 明确检查用户是否已登录
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean isLoggedIn = auth != null && auth.isAuthenticated()
                && !"anonymousUser".equals(auth.getPrincipal());

        WebPrincipal principal;
        if (isLoggedIn) {
            principal = new WebPrincipal(WebPrincipal.USER, auth.getName());
        } else {
            // 使用浏览器提供的 userId 或生成一个匿名 ID
            String userId = request.getHeader("X-Web-User-Id");
            if (userId == null || userId.isBlank()) {
                userId = "anonymous-" + java.util.UUID.randomUUID();
            }
            principal = new WebPrincipal(WebPrincipal.ANONYMOUS, userId);
        }

        return ResponseEntity.ok(usageService.usage(principal));
    }
}

package com.youkeda.assistant.channel.web;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Web 请求身份，控制器在每个请求开始时解析并绑定到当前线程。
 * {@link #current()} 供下游服务（如 {@link WebResourceAccessService}）调用，
 * 返回 {@value #ANONYMOUS} 或 {@value #USER} 类型加上 ownerId。
 */
public record WebPrincipal(String type, String ownerId) {

    public static final String ANONYMOUS = "ANONYMOUS";
    public static final String USER = "USER";

    private static final ThreadLocal<WebPrincipal> CURRENT = new ThreadLocal<>();

    /**
     * 返回当前请求绑定的身份。未绑定时抛 {@link WebResourceAccessException}，
     * 错误码为 {@link WebResourceAccessService#WEB_AUTH_REQUIRED}。
     */
    public static WebPrincipal current() {
        WebPrincipal principal = CURRENT.get();
        if (principal != null) return principal;
        // 回退：尝试 Spring Security 上下文
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (isRealUser(auth)) {
            return new WebPrincipal(USER, auth.getName());
        }
        throw new WebResourceAccessException(
                WebResourceAccessService.WEB_AUTH_REQUIRED, "未认证：请先登录或提供匿名身份");
    }

    /**
     * 解析请求身份：已登录用户优先使用 Spring Security 当前用户名，
     * 否则回退到浏览器提供的 userId。
     */
    public static WebPrincipal resolve(String browserUserId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (isRealUser(auth)) {
            return new WebPrincipal(USER, auth.getName());
        }
        String id = browserUserId != null && !browserUserId.isBlank()
                ? browserUserId : "web-user-" + java.util.UUID.randomUUID();
        return new WebPrincipal(ANONYMOUS, id);
    }

    /**
     * 检查是否是真实登录用户（非匿名）。
     */
    private static boolean isRealUser(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) {
            return false;
        }
        Object principal = auth.getPrincipal();
        return !"anonymousUser".equals(principal);
    }

    /** 将身份绑定到当前线程（控制器入口调用）。 */
    public static void bind(WebPrincipal principal) { CURRENT.set(principal); }

    /** 从当前线程清除绑定（请求结束时调用）。 */
    public static void unbind() { CURRENT.remove(); }
}

package com.youkeda.assistant.infrastructure.mcp.browser.api;

public record BrowserResult(
        boolean success,
        String action,
        String url,
        String title,
        String pageText,
        boolean humanVerificationRequired,
        boolean authenticationRequired,
        boolean screenshotQueued,
        String message
) {
    static BrowserResult completed(
            String action, String url, String title, String pageText,
            boolean humanVerificationRequired, boolean authenticationRequired,
            boolean screenshotQueued) {
        String message = humanVerificationRequired
                ? "检测到网页安全验证。立即停止点击、填写、刷新和跳转。"
                        + "请用户在当前可见浏览器中手动完成验证，然后回复“验证完成”。"
                        + "收到回复后只调用 browserReadPage 检查页面，禁止重新打开网站。"
                : authenticationRequired
                ? "检测到登录页面或登录弹窗。停止自动填写手机号、密码和验证码。"
                        + "请用户在当前可见浏览器中手动登录或关闭登录弹窗，然后回复“登录处理完成”。"
                        + "收到回复后只调用 browserReadPage 检查页面，禁止重新打开网站。"
                : "动作已完成。可以继续调用浏览器工具完成本次请求。"
                        + "最终回复需要描述当前状态和页面内容，并询问用户下一步。"
                        + (screenshotQueued ? "系统会在文字后附加最新页面截图。"
                        : "本次截图不可用，页面文字状态仍然有效。");
        return new BrowserResult(true, action, url, title, pageText,
                humanVerificationRequired, authenticationRequired,
                screenshotQueued, message);
    }
}

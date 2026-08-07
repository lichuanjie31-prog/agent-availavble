package com.youkeda.assistant.infrastructure.mcp.browser.runtime;

import java.util.Locale;

/** 识别需要用户在可见浏览器中亲自完成的网页验证。 */
final class BrowserVerificationDetector {
    boolean requiresHuman(String url, String title, String pageText) {
        String normalizedUrl = normalize(url);
        String normalizedTitle = normalize(title);
        String normalizedText = normalize(pageText);
        boolean knownVerificationUrl = normalizedUrl.contains("/captcha/")
                || normalizedUrl.contains("captcha")
                || normalizedUrl.contains("challenge");
        boolean verificationTitle = containsAny(normalizedTitle,
                "安全验证", "验证码", "人机验证", "security check", "captcha");
        boolean verificationInstruction = containsAny(normalizedText,
                "请完成下方验证", "拖动左侧滑块", "完成验证后继续", "人机验证",
                "verify you are human", "recaptcha", "hcaptcha");
        return verificationTitle || verificationInstruction
                || knownVerificationUrl && normalizedText.contains("验证");
    }

    boolean requiresAuthentication(String title, String pageText) {
        String normalizedTitle = normalize(title);
        String normalizedText = normalize(pageText);
        boolean loginPage = containsAny(normalizedTitle, "登录", "sign in", "log in");
        boolean loginDialog = containsAny(normalizedText,
                "扫码登录", "验证码登录", "密码登录", "请输入手机号",
                "获取验证码", "sign in", "log in");
        return loginPage || loginDialog;
    }

    private static boolean containsAny(String value, String... candidates) {
        for (String candidate : candidates) {
            if (value.contains(candidate)) return true;
        }
        return false;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}

package com.youkeda.assistant.infrastructure.mcp.browser.runtime;

public record BrowserOperation(
        String action,
        String url,
        String title,
        String pageText,
        byte[] screenshot,
        boolean humanVerificationRequired,
        boolean authenticationRequired
) {
}

package com.youkeda.assistant.infrastructure.mcp.browser.runtime;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BrowserSecurityPolicyTest {
    private final BrowserSecurityPolicy policy = new BrowserSecurityPolicy();

    @Test
    void acceptsPublicHttpsUrl() {
        assertEquals("https://example.com/path", policy
                .validateNavigationUrl("https://example.com/path").toString());
    }

    @Test
    void rejectsLocalAndUnsupportedUrls() {
        assertThrows(IllegalArgumentException.class,
                () -> policy.validateNavigationUrl("http://127.0.0.1/admin"));
        assertThrows(IllegalArgumentException.class,
                () -> policy.validateNavigationUrl("file:///etc/passwd"));
    }
}

package com.youkeda.assistant.infrastructure.mcp.browser.client;

import com.youkeda.assistant.infrastructure.mcp.browser.config.BrowserProperties;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

class BrowserMcpClientTest {
    @Test
    void startsPinnedIsolatedServerWithPrivateNetworkGuards() {
        List<String> command = BrowserMcpClient.processCommand(new BrowserProperties());

        assertTrue(command.contains("chrome-devtools-mcp@1.6.0"));
        assertTrue(command.contains("--headless=true"));
        assertTrue(command.contains("--isolated=true"));
        assertTrue(command.contains("--no-usage-statistics"));
        assertTrue(command.contains("--blocked-url-pattern=http://127.*/*"));
        assertTrue(command.contains("--blocked-url-pattern=https://192.168.*/*"));
        assertTrue(command.contains("--blocked-url-pattern=http://[\\:\\:1]/*"));
        assertFalse(command.contains("--blocked-url-pattern=http://[::1]/*"));
    }
}

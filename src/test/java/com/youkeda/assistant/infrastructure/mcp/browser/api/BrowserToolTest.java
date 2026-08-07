package com.youkeda.assistant.infrastructure.mcp.browser.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.infrastructure.mcp.browser.delivery.BrowserScreenshotStore;
import com.youkeda.assistant.infrastructure.mcp.browser.runtime.BrowserOperation;
import com.youkeda.assistant.infrastructure.mcp.browser.runtime.BrowserRuntime;
import com.youkeda.assistant.platform.tool.context.ToolExecutionContext;
import com.youkeda.assistant.platform.tool.context.ToolExecutionContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BrowserToolTest {
    private final BrowserRuntime runtime = mock(BrowserRuntime.class);
    private final BrowserScreenshotStore screenshotStore = mock(BrowserScreenshotStore.class);
    private final BrowserTool tool = new BrowserTool(runtime, screenshotStore, new ObjectMapper());

    @AfterEach
    void clearContext() {
        ToolExecutionContextHolder.clear();
    }

    @Test
    void storesLatestScreenshotForDeliveryAfterRequest() {
        ToolExecutionContextHolder.set(
                new ToolExecutionContext("account:user", "turn-1", "call-1"));
        byte[] screenshot = {4, 5, 6};
        BrowserOperation operation = new BrowserOperation(
                "打开网页", "https://example.com", "Example", "page", screenshot,
                false, false);
        when(runtime.open("account:user", "https://example.com")).thenReturn(operation);

        String result = tool.browserOpen("https://example.com");

        verify(screenshotStore).save("account:user", screenshot, "打开网页");
        assertTrue(result.contains("\"success\":true"));
        assertTrue(result.contains("\"screenshotQueued\":true"));
    }

    @Test
    void refusesExecutionWithoutTrustedContext() {
        assertThrows(IllegalStateException.class, tool::browserReadPage);
    }
}

package com.youkeda.assistant.infrastructure.mcp.browser.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.infrastructure.mcp.browser.config.BrowserProperties;
import org.springframework.stereotype.Component;

@Component
public final class BrowserMcpClientFactory {
    private final BrowserProperties properties;
    private final ObjectMapper objectMapper;

    public BrowserMcpClientFactory(BrowserProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public BrowserMcpClient create() {
        return BrowserMcpClient.start(properties, objectMapper);
    }
}

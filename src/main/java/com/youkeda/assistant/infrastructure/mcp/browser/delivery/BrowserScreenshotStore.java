package com.youkeda.assistant.infrastructure.mcp.browser.delivery;

import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Component
public final class BrowserScreenshotStore {
    private final ConcurrentMap<String, BrowserScreenshot> screenshots = new ConcurrentHashMap<>();

    public void save(String conversationKey, byte[] bytes, String action) {
        if (conversationKey == null || conversationKey.isBlank() || bytes == null) {
            throw new IllegalArgumentException("浏览器截图缺少会话或图片数据");
        }
        screenshots.put(conversationKey, new BrowserScreenshot(bytes, action));
    }

    Optional<BrowserScreenshot> take(String conversationKey) {
        return Optional.ofNullable(screenshots.remove(conversationKey));
    }

    void clear(String conversationKey) {
        screenshots.remove(conversationKey);
    }
}

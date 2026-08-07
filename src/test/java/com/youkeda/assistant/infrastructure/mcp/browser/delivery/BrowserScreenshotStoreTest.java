package com.youkeda.assistant.infrastructure.mcp.browser.delivery;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BrowserScreenshotStoreTest {
    private final BrowserScreenshotStore store = new BrowserScreenshotStore();

    @Test
    void keepsOnlyLatestScreenshotForEachConversation() {
        store.save("account:user-1", new byte[]{1}, "打开网页");
        store.save("account:user-1", new byte[]{2}, "点击视频");
        store.save("account:user-2", new byte[]{3}, "打开网页");

        BrowserScreenshot userOne = store.take("account:user-1").orElseThrow();
        assertArrayEquals(new byte[]{2}, userOne.bytes());
        assertEquals("点击视频", userOne.action());
        assertTrue(store.take("account:user-1").isEmpty());
        assertArrayEquals(new byte[]{3}, store.take("account:user-2").orElseThrow().bytes());
    }
}

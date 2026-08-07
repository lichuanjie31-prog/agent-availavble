package com.youkeda.assistant.infrastructure.mcp.recruitment;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** 需要 Node.js、npx、Edge 和网络；默认跳过，仅供手动验收。 */
@EnabledIfSystemProperty(named = "liepin.mcp.smoke", matches = "true")
class LiepinMcpSmokeTest {

    @Test
    void searchesPublicLiepinPageThroughRealMcpProcess() {
        PlaywrightMcpSession session = new PlaywrightMcpSession(new PlaywrightMcpProperties());
        try {
            String snapshot = session.call("browser_navigate", Map.of(
                    "url", new LiepinUrlPolicy().searchUrl("Java 后端", null)));

            assertTrue(snapshot.contains("liepin.com"));
            assertTrue(snapshot.contains("Java"));
        } finally {
            session.close();
        }
    }
}

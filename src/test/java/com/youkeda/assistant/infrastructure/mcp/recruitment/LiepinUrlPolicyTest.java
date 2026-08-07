package com.youkeda.assistant.infrastructure.mcp.recruitment;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiepinUrlPolicyTest {

    private final LiepinUrlPolicy policy = new LiepinUrlPolicy();

    @Test
    void buildsEncodedPublicSearchUrl() {
        String url = policy.searchUrl("Java 后端", "上海");

        assertTrue(url.startsWith("https://www.liepin.com/zhaopin/?"));
        assertTrue(url.contains("key=Java+%E5%90%8E%E7%AB%AF+%E4%B8%8A%E6%B5%B7"));
    }

    @Test
    void acceptsHttpsJobDetailUrl() {
        String url = "https://www.liepin.com/job/123.shtml?mscid=abc";

        assertEquals(url, policy.requireJobDetailUrl(url));
    }

    @Test
    void rejectsForeignHostAndHostSuffixTrick() {
        assertThrows(IllegalArgumentException.class,
                () -> policy.requireJobDetailUrl("https://evil.example/job/123"));
        assertThrows(IllegalArgumentException.class,
                () -> policy.requireJobDetailUrl("https://www.liepin.com.evil.example/job/123"));
    }

    @Test
    void rejectsNonJobPageAndHttp() {
        assertThrows(IllegalArgumentException.class,
                () -> policy.requireJobDetailUrl("https://www.liepin.com/zhaopin/"));
        assertThrows(IllegalArgumentException.class,
                () -> policy.requireJobDetailUrl("http://www.liepin.com/job/123"));
    }
}

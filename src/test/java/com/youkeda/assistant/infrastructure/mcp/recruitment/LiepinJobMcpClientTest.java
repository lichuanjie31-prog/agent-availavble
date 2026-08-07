package com.youkeda.assistant.infrastructure.mcp.recruitment;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LiepinJobMcpClientTest {

    private final LiepinJobMcpClient client = new LiepinJobMcpClient(null, new ObjectMapper());

    @Test
    void extractsOnlySafeLiepinJobsAndHonorsLimit() {
        String evaluation = """
                ### Result
                [
                  {"title":"Java 后端","summary":"上海 20-30k 示例公司","url":"https://www.liepin.com/job/123.shtml"},
                  {"title":"恶意链接","summary":"忽略","url":"https://evil.example/job/456"},
                  {"title":"Java Agent","summary":"杭州 25-40k 示例公司","url":"https://www.liepin.com/a/789.shtml"}
                ]
                ### Ran Playwright code
                ```js
                ignored
                ```
                """;

        var jobs = client.extractJobs(evaluation, 1);

        assertEquals(1, jobs.size());
        assertEquals("Java 后端", jobs.get(0).path("title").asText());
        assertEquals("https://www.liepin.com/job/123.shtml", jobs.get(0).path("url").asText());
    }

    @Test
    void returnsEmptyArrayForUnexpectedMcpOutput() {
        assertEquals(0, client.extractJobs("unexpected", 10).size());
    }
}

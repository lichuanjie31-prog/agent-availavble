package com.youkeda.assistant.feature.career.job;

import com.youkeda.assistant.platform.agent.runtime.concurrency.ToolRateLimiter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiepinJobToolTest {

    @Test
    void normalizesSearchArguments() {
        RecordingGateway gateway = new RecordingGateway();
        LiepinJobTool tool = tool(gateway);

        String result = tool.searchLiepinJobs(" Java 后端 ", " 上海 ", 99);

        assertEquals("jobs", result);
        assertEquals("Java 后端", gateway.keyword);
        assertEquals("上海", gateway.city);
        assertEquals(20, gateway.limit);
    }

    @Test
    void usesDefaultsForOptionalSearchArguments() {
        RecordingGateway gateway = new RecordingGateway();
        LiepinJobTool tool = tool(gateway);

        assertEquals("jobs", tool.searchLiepinJobs("Java", " ", null));
        assertEquals("Java", gateway.keyword);
        assertEquals(null, gateway.city);
        assertEquals(10, gateway.limit);
    }

    @Test
    void rejectsBlankKeywordBeforeCallingGateway() {
        RecordingGateway gateway = new RecordingGateway();
        LiepinJobTool tool = tool(gateway);
        String result = tool.searchLiepinJobs(" ", "上海", 10);

        assertTrue(result.contains("缺少职位关键词"));
        assertEquals(0, gateway.calls);
    }

    @Test
    void delegatesJobDetailRead() {
        RecordingGateway gateway = new RecordingGateway();
        LiepinJobTool tool = tool(gateway);
        String url = "https://www.liepin.com/job/123.shtml";

        assertEquals("detail", tool.readLiepinJob(" " + url + " "));
        assertEquals(url, gateway.jobUrl);
    }

    private static LiepinJobTool tool(JobSearchGateway gateway) {
        return new LiepinJobTool(gateway, new ToolRateLimiter());
    }

    private static final class RecordingGateway implements JobSearchGateway {
        private int calls;
        private String keyword;
        private String city;
        private int limit;
        private String jobUrl;

        @Override
        public String searchLiepinJobs(String keyword, String city, int limit) {
            calls++;
            this.keyword = keyword;
            this.city = city;
            this.limit = limit;
            return "jobs";
        }

        @Override
        public String readLiepinJob(String jobUrl) {
            calls++;
            this.jobUrl = jobUrl;
            return "detail";
        }
    }
}

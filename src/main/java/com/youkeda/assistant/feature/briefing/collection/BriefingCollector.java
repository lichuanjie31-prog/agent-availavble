package com.youkeda.assistant.feature.briefing.collection;

import com.youkeda.assistant.feature.briefing.core.BriefingExecutionSupport;
import com.youkeda.assistant.feature.briefing.domain.BriefingRequest;
import com.youkeda.assistant.feature.chat.tool.news.NewsTool;
import com.youkeda.assistant.feature.chat.tool.search.WebSearchTool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 采集简报资料，并在网页搜索不可用时降级到新闻接口。
 */
@Component
public final class BriefingCollector {

    private static final Logger log = LoggerFactory.getLogger(BriefingCollector.class);

    private final NewsQuery newsQuery;
    private final WebQuery webQuery;
    private final Duration searchTimeout;

    @Autowired
    public BriefingCollector(
            NewsTool newsTool,
            WebSearchTool webSearchTool,
            @Value("${agent.loop.smart-briefing.search-timeout:15s}") Duration searchTimeout) {
        this(
                newsTool::searchNews,
                (topic, maxResults) -> webSearchTool.searchWeb(
                        topic + " 最新消息", "week", maxResults),
                searchTimeout);
    }

    public BriefingCollector(
            NewsQuery newsQuery,
            WebQuery webQuery,
            Duration searchTimeout) {
        this.newsQuery = Objects.requireNonNull(newsQuery, "newsQuery 不能为空");
        this.webQuery = Objects.requireNonNull(webQuery, "webQuery 不能为空");
        this.searchTimeout = BriefingExecutionSupport.requirePositive(searchTimeout, "搜索超时");
    }

    public BriefingMaterials collect(BriefingRequest request) {
        Map<String, String> newsByTopic = new LinkedHashMap<>();
        List<String> warnings = new ArrayList<>();
        for (String topic : request.topics()) {
            String query = request.focus().isBlank()
                    ? topic : topic + " " + request.focus();
            String news = queryNews(query, request.maxNewsPerTopic(), warnings);
            if (news != null) {
                newsByTopic.put(topic, news);
            }
        }
        return new BriefingMaterials(newsByTopic, warnings);
    }

    private String queryNews(String topic, int maxResults, List<String> warnings) {
        try {
            String webResults = BriefingExecutionSupport.withTimeout(
                    "网页搜索“" + topic + "”",
                    searchTimeout,
                    () -> webQuery.search(topic, maxResults));
            if (isUsable(webResults)) {
                return webResults;
            }
            warnings.add("网页搜索“" + topic + "”失败："
                    + BriefingExecutionSupport.safe(webResults));
        } catch (RuntimeException error) {
            warnings.add("网页搜索“" + topic + "”异常："
                    + BriefingExecutionSupport.safe(error.getMessage()));
        }

        try {
            String news = BriefingExecutionSupport.withTimeout(
                    "新闻接口“" + topic + "”",
                    searchTimeout,
                    () -> newsQuery.search(topic, "zh", maxResults));
            if (isUsable(news)) {
                log.info("网页搜索不可用，已使用新闻接口降级: topic={}", topic);
                return news;
            }
            warnings.add("新闻接口查询“" + topic + "”失败："
                    + BriefingExecutionSupport.safe(news));
        } catch (RuntimeException error) {
            warnings.add("新闻接口查询“" + topic + "”异常："
                    + BriefingExecutionSupport.safe(error.getMessage()));
        }
        return null;
    }

    private static boolean isUsable(String result) {
        if (result == null || result.isBlank()) {
            return false;
        }
        return !result.startsWith("错误：")
                && !result.startsWith("新闻查询失败：")
                && !result.startsWith("没有找到")
                && !result.startsWith("未找到")
                && !result.startsWith("搜索配额已用完")
                && !result.startsWith("今日搜索次数已达上限")
                && !result.startsWith("该工具在短时间内已被调用");
    }

    @FunctionalInterface
    public interface NewsQuery {
        String search(String topic, String language, int maxResults);
    }

    @FunctionalInterface
    public interface WebQuery {
        String search(String topic, int maxResults);
    }
}

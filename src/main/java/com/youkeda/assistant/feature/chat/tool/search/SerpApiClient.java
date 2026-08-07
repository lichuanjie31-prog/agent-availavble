package com.youkeda.assistant.feature.chat.tool.search;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;

/**
 * SerpAPI 客户端 —— 调用 Google 搜索获取结构化结果。
 *
 * <p>申请 API Key：https://serpapi.com/ → 注册 → Dashboard → API Key</p>
 *
 * @see <a href="https://serpapi.com/search-api">SerpAPI 文档</a>
 */
@Component
public class SerpApiClient {

    private static final Logger log = LoggerFactory.getLogger(SerpApiClient.class);

    private static final String SEARCH_URL = "https://serpapi.com/search.json";

    /** 时间范围映射：day/week/month/year → SerpAPI tbs 参数 */
    private static final java.util.Map<String, String> TIME_RANGE_MAP = java.util.Map.of(
            "day", "qdr:d",
            "week", "qdr:w",
            "month", "qdr:m",
            "year", "qdr:y"
    );

    private final String apiKey;
    private final RestClient restClient;

    public SerpApiClient(
            @Value("${serpapi.api-key:}") String apiKey,
            RestClient.Builder restClientBuilder) {
        this.apiKey = apiKey;
        this.restClient = restClientBuilder
                .defaultHeader("Accept", "application/json")
                .build();
        if (apiKey.isBlank()) {
            log.warn("SerpAPI Key 未配置（serpapi.api-key），网页搜索将无法使用。");
        }
    }

    /**
     * 执行 Google 搜索。
     *
     * @param query       搜索关键词
     * @param timeRange   时间范围：day/week/month/year，null 表示不限
     * @param maxResults  最大返回条数（1-10）
     * @return 搜索结果列表；API 错误时返回空列表
     */
    public List<WebSearchResult> search(String query, String timeRange, int maxResults) {
        if (apiKey.isBlank()) {
            log.error("SerpAPI Key 未配置，请设置 serpapi.api-key");
            return List.of();
        }

        try {
            JsonNode response = restClient.get()
                    .uri(uriBuilder -> {
                        var builder = uriBuilder
                                .path(SEARCH_URL)
                                .queryParam("api_key", apiKey)
                                .queryParam("engine", "google")
                                .queryParam("q", query.trim())
                                .queryParam("num", maxResults)
                                .queryParam("hl", "zh-CN")
                                .queryParam("gl", "cn");

                        String tbs = toTbs(timeRange);
                        if (tbs != null) {
                            builder.queryParam("tbs", tbs);
                        }

                        return builder.build();
                    })
                    .retrieve()
                    .body(JsonNode.class);

            if (response == null) {
                log.error("SerpAPI 返回空响应：query={}", query);
                return List.of();
            }

            // 检查是否有错误
            if (response.has("error")) {
                log.error("SerpAPI 错误：{}", response.path("error").asText());
                return List.of();
            }

            JsonNode organicResults = response.path("organic_results");
            if (!organicResults.isArray() || organicResults.isEmpty()) {
                log.info("SerpAPI 无搜索结果：query={}", query);
                return List.of();
            }

            List<WebSearchResult> results = new ArrayList<>();
            for (JsonNode item : organicResults) {
                results.add(new WebSearchResult(
                        text(item, "title"),
                        text(item, "snippet"),
                        text(item, "link"),
                        text(item, "displayed_link"),
                        item.path("position").asInt(0)
                ));
            }

            return results;

        } catch (Exception e) {
            log.error("SerpAPI 调用异常：query={}", query, e);
            return List.of();
        }
    }

    /**
     * 将用户友好的时间范围转换为 SerpAPI 的 tbs 参数。
     */
    private static String toTbs(String timeRange) {
        if (timeRange == null || timeRange.isBlank()) {
            return null;
        }
        return TIME_RANGE_MAP.get(timeRange.trim().toLowerCase());
    }

    private static String text(JsonNode node, String field) {
        String value = node.path(field).asText("");
        return value.isBlank() ? "暂无" : value;
    }
}

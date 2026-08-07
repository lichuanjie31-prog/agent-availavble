package com.youkeda.assistant.feature.chat.tool.news;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

@Component
@ToolBean
public final class NewsTool {

    private final RestClient client;
    private final ObjectMapper objectMapper;
    private final String apiKey;

    public NewsTool(RestClient.Builder builder,
                    ObjectMapper objectMapper,
                    @Value("${news.api-key:}") String apiKey,
                    @Value("${news.base-url:https://apis.tianapi.com}") String baseUrl) {
        this.client = builder.baseUrl(baseUrl).build();
        this.objectMapper = objectMapper;
        this.apiKey = apiKey;
    }

    @Tool("搜索近期新闻。用户询问最新新闻、近期事件或某个主题的新闻报道时调用。"
            + "返回新闻标题、来源、发布时间、简介和原文链接。")
    public String searchNews(
            @P("新闻搜索关键词，例如 人工智能、OpenAI、世界杯") String keyword,
            @P(value = "新闻语言，两位语言代码，例如 zh 或 en；不传默认 zh", required = false) String language,
            @P(value = "返回数量，1 到 10；不传默认 5", required = false) Integer maxResults) {
        if (keyword == null || keyword.isBlank() || keyword.length() > 100) {
            return "错误：请提供不超过100个字符的新闻关键词";
        }
        if (apiKey == null || apiKey.isBlank()) {
            return "错误：未配置 TIANHANG_API_KEY";
        }

        String lang = language == null || language.isBlank() ? "zh" : language.trim().toLowerCase();
        if (!"zh".equals(lang)) {
            return "错误：当前新闻接口仅支持中文新闻";
        }
        int limit = maxResults == null ? 5 : Math.max(1, Math.min(maxResults, 10));

        try {
            String body = client.get()
                    .uri(uri -> uri.path("/generalnews/index")
                            .queryParam("key", apiKey)
                            .queryParam("num", limit)
                            .queryParam("form", 1)
                            .queryParam("word", keyword.trim())
                            .build())
                    .retrieve()
                    .body(String.class);

            JsonNode root = objectMapper.readTree(body);
            if (root.path("code").asInt() != 200) {
                return "新闻查询失败：" + root.path("msg").asText("未知错误");
            }
            JsonNode articles = root.path("result").path("list");
            if (!articles.isArray() || articles.isEmpty()) {
                return "没有找到与“" + keyword.trim() + "”相关的近期新闻";
            }

            return StreamSupport.stream(articles.spliterator(), false)
                    .limit(limit)
                    .map(NewsTool::formatArticle)
                    .collect(Collectors.joining("\n\n"));
        } catch (Exception e) {
            return "新闻查询失败：" + e.getMessage();
        }
    }

    private static String formatArticle(JsonNode article) {
        return "标题：%s\n来源：%s\n发布时间：%s\n简介：%s\n链接：%s".formatted(
                text(article, "title"),
                text(article, "source"),
                text(article, "ctime"),
                text(article, "description"),
                text(article, "url"));
    }

    private static String text(JsonNode node, String field) {
        String value = node.path(field).asText("");
        return value.isBlank() ? "暂无" : value;
    }
}

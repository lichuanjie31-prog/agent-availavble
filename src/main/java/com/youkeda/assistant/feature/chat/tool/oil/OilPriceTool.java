package com.youkeda.assistant.feature.chat.tool.oil;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
@ToolBean
public final class OilPriceTool {

    private static final Logger log = LoggerFactory.getLogger(OilPriceTool.class);

    private final RestClient client;
    private final ObjectMapper objectMapper;
    private final String apiKey;

    public OilPriceTool(RestClient.Builder builder,
                        ObjectMapper objectMapper,
                        @Value("${oil.api-key:}") String apiKey,
                        @Value("${oil.base-url:https://apis.tianapi.com}") String baseUrl) {
        this.client = builder.baseUrl(baseUrl).build();
        this.objectMapper = objectMapper;
        this.apiKey = apiKey;
    }

    @Tool("查询中国指定省级行政区的实时油价，包括0号柴油及89、92、95、98号汽油价格。")
    public String getOilPrice(
            @P("省级行政区名称，例如 湖北、上海、内蒙古；可以带省、市或自治区后缀") String province) {
        if (province == null || province.isBlank() || province.length() > 20) {
            throw new IllegalArgumentException("请提供正确的省级行政区名称");
        }
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("油价查询服务暂未配置，请联系管理员");
        }

        String prov = province.trim().replaceFirst(
                "(壮族自治区|回族自治区|维吾尔自治区|特别行政区|自治区|省|市)$", "");
        try {
            String body = client.get()
                    .uri(uri -> uri.path("/oilprice/index")
                            .queryParam("key", apiKey)
                            .queryParam("prov", prov)
                            .build())
                    .retrieve()
                    .body(String.class);
            JsonNode root = objectMapper.readTree(body);
            int code = root.path("code").asInt(-1);
            if (code != 200) {
                String msg = root.path("msg").asText("未知错误");
                log.warn("油价API返回非200: code={} msg={} prov={}", code, msg, prov);
                throw new RuntimeException("油价查询失败：" + msg);
            }

            JsonNode result = root.path("result");
            return """
                    %s实时油价（元/升）
                    0号柴油：%s
                    89号汽油：%s
                    92号汽油：%s
                    95号汽油：%s
                    98号汽油：%s
                    更新时间：%s""".formatted(
                    text(result, "prov"), text(result, "p0"), text(result, "p89"),
                    text(result, "p92"), text(result, "p95"), text(result, "p98"),
                    text(result, "time"));
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            log.warn("油价API调用异常: prov={} error={}", prov, e.getMessage());
            throw new RuntimeException("油价查询失败：" + e.getMessage(), e);
        }
    }

    private static String text(JsonNode node, String field) {
        String value = node.path(field).asText("");
        return value.isBlank() ? "暂无" : value;
    }
}

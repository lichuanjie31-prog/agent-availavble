package com.youkeda.assistant.feature.chat.tool.mobile;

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

/**
 * 常用电话查询工具
 */
@Component
@ToolBean
public final class MobileTool {
    private static final Logger log = LoggerFactory.getLogger(MobileTool.class);

    private final RestClient client;
    private final ObjectMapper objectMapper;
    private final String apiKey;

    public MobileTool(RestClient.Builder builder,
                      ObjectMapper objectMapper,
                      @Value("${mobile.api-key:}") String apiKey,
                      @Value("${mobile.base-url:https://apis.tianapi.com}") String baseUrl) {
        this.client = builder.baseUrl(baseUrl).build();
        this.objectMapper = objectMapper;
        this.apiKey = apiKey;
    }

    @Tool("查询中国政府机关、银行、电商、快递、学校等全国常用机构对外联系电话。当用户询问某机构的客服电话、官方电话、联系电话时调用。")
    public String queryPhone(
            @P("机构名称或关键词，例如：工商银行、京东快递、北京大学、北京市公安局") String word) {
        if (word == null || word.isBlank()) {
            return "请提供正确的机构名称或关键词";
        }
        if (apiKey == null || apiKey.isBlank()) {
            log.warn("未配置 mobile.api-key，无法查询常用电话");
            return "未配置电话查询 API Key，请联系管理员";
        }

        String keyword = word.trim();
        try {
            log.info("查询常用电话 keyword={}", keyword);
            String body = client.get()
                    .uri(uri -> uri.path("/telephone/index")
                            .queryParam("key", apiKey)
                            .queryParam("word", keyword)
                            .build())
                    .retrieve()
                    .body(String.class);

            JsonNode root = objectMapper.readTree(body);
            int code = root.path("code").asInt(0);
            if (code != 200) {
                String msg = root.path("msg").asText("未知错误");
                log.warn("常用电话查询失败 code={} msg={}", code, msg);
                return "电话查询失败：" + msg;
            }

            JsonNode result = root.path("result");
            if (result.isMissingNode() || (result.isArray() && result.isEmpty())) {
                return "未找到【" + keyword + "】的联系电话";
            }

            StringBuilder sb = new StringBuilder();
            sb.append("【").append(keyword).append("】常用联系电话\n");

            if (result.isArray()) {
                for (JsonNode item : result) {
                    sb.append(formatEntry(item)).append("\n");
                }
            } else {
                sb.append(formatEntry(result)).append("\n");
            }

            log.info("常用电话查询成功 keyword={}", keyword);
            return sb.toString().trim();
        } catch (Exception e) {
            log.error("常用电话查询异常 keyword={}", keyword, e);
            return "电话查询失败：" + e.getMessage();
        }
    }

    private String formatEntry(JsonNode node) {
        String name = text(node, "name");
        if (name.isBlank()) {
            name = text(node, "word");
        }
        String telephone = text(node, "telephone");
        if (telephone.isBlank()) {
            telephone = text(node, "tel");
        }
        if (telephone.isBlank()) {
            telephone = text(node, "phone");
        }

        if (name.isBlank()) {
            return "电话：" + (telephone.isBlank() ? "暂无" : telephone);
        }
        return name + "：" + (telephone.isBlank() ? "暂无" : telephone);
    }

    private static String text(JsonNode node, String field) {
        String value = node.path(field).asText("");
        return value.isBlank() ? "" : value.trim();
    }
}

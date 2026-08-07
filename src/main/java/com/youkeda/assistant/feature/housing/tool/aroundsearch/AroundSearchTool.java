package com.youkeda.assistant.feature.housing.tool.aroundsearch;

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

import java.util.ArrayList;
import java.util.List;

/**
 * 高德地图周边搜索工具
 */
@Component
@ToolBean
public class AroundSearchTool {

    private static final Logger log = LoggerFactory.getLogger(AroundSearchTool.class);
    private static final String AMAP_BASE_URL = "https://restapi.amap.com";
    private static final int DEFAULT_RADIUS = 3000;
    private static final int MAX_RADIUS = 50000;
    private static final int MAX_RESULTS = 8;

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String amapKey;

    public AroundSearchTool(RestClient.Builder builder,
                            ObjectMapper objectMapper,
                            @Value("${amap.api-key:}") String amapKey) {
        this.restClient = builder.baseUrl(AMAP_BASE_URL).build();
        this.objectMapper = objectMapper;
        this.amapKey = amapKey;
    }

    @Tool("查询指定位置周边生活场所，可搜索奶茶店、饭店、药店、停车场、酒店、加油站、银行等。用户询问XX附近/周边/旁边有什么场所时调用。")
    public String searchAround(
            @P("查询位置，支持详细地址/城市，例如：杭州市余杭区文一西路、北京朝阳") String address,
            @P("要搜索的场所关键词，例如：奶茶店、药店、停车场、饭店、酒店") String keywords,
            @P(value = "搜索半径，单位米，默认3000（3公里），最大20000", required = false) Integer radius) {

        if (address == null || address.isBlank()) {
            return "查询位置不能为空，请输入城市或详细地址";
        }
        if (keywords == null || keywords.isBlank()) {
            return "搜索关键词不能为空，例如药店、停车场、奶茶店";
        }
        if (amapKey == null || amapKey.isBlank()) {
            log.warn("未配置高德地图 amap.api-key，周边搜索功能不可用");
            return "系统未配置高德地图密钥，无法查询周边场所";
        }

        String addrTrim = address.trim();
        String keyTrim = keywords.trim();
        int searchRadius = (radius == null || radius <= 0) ? DEFAULT_RADIUS : Math.min(radius, MAX_RADIUS);

        try {
            log.info("高德周边搜索请求，地址={}，关键词={}，半径={}米", addrTrim, keyTrim, searchRadius);

            // 地理编码，地址转经纬度
            String location = geocode(addrTrim);
            if (location == null) {
                return "无法定位【" + addrTrim + "】，请尝试使用更详细的城市或地址";
            }

            // 周边搜索get请求
            String respBody = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/v3/place/around")
                            .queryParam("key", amapKey)
                            .queryParam("location", location)
                            .queryParam("keywords", keyTrim)
                            .queryParam("radius", searchRadius)
                            .queryParam("offset", MAX_RESULTS)
                            .queryParam("page", 1)
                            .build())
                    .retrieve()
                    .body(String.class);
            // 解析高德返回JSON
            JsonNode root = objectMapper.readTree(respBody);
            // 高德状态码：1=成功 0=失败
            String status = root.path("status").asText("0");
            if (!"1".equals(status)) {
                String info = root.path("info").asText("接口调用失败");
                log.warn("高德周边搜索接口失败，info={}", info);
                return "周边场所查询失败：" + info;
            }

            JsonNode poisNode = root.path("pois");
            List<String> lines = new ArrayList<>();
            if (poisNode.isArray()) {
                for (JsonNode item : poisNode) {
                    lines.add(formatPoi(item));
                }
            }

            if (lines.isEmpty()) {
                return "在【" + addrTrim + "】附近未找到【" + keyTrim + "】相关场所";
            }

            log.info("高德周边搜索成功，匹配场所数量={}", lines.size());
            StringBuilder sb = new StringBuilder();
            sb.append("【").append(addrTrim).append("】附近的【").append(keyTrim).append("】（半径").append(searchRadius).append("米）：\n");
            for (int i = 0; i < lines.size(); i++) {
                sb.append(i + 1).append(". ").append(lines.get(i)).append("\n");
            }
            return sb.toString().trim();

        } catch (Exception e) {
            log.error("高德周边搜索异常，地址={}，关键词={}", addrTrim, keyTrim, e);
            return "查询周边场所发生异常：" + e.getMessage();
        }
    }

    // 地理编码：地址 -> 经纬度（格式：lng,lat）
    private String geocode(String address) {
        try {
            String respBody = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/v3/geocode/geo")
                            .queryParam("key", amapKey)
                            .queryParam("address", address)
                            .build())
                    .retrieve()
                    .body(String.class);

            JsonNode root = objectMapper.readTree(respBody);
            if (!"1".equals(root.path("status").asText("0"))) {
                log.warn("高德地理编码失败，address={}，info={}", address, root.path("info").asText());
                return null;
            }
            JsonNode geocodes = root.path("geocodes");
            if (geocodes.isArray() && geocodes.size() > 0) {
                return geocodes.get(0).path("location").asText(null);
            }
            return null;
        } catch (Exception e) {
            log.error("高德地理编码异常，address={}", address, e);
            return null;
        }
    }

    // 格式化单条 POI
    private String formatPoi(JsonNode item) {
        String name = text(item, "name");
        String addr = text(item, "address");
        String tel = text(item, "tel");
        String distance = text(item, "distance");
        String type = text(item, "type");

        StringBuilder sb = new StringBuilder();
        sb.append(name);
        if (!addr.isBlank()) sb.append(" | 地址：").append(addr);
        if (!distance.isBlank()) sb.append(" | 距离：").append(distance).append("米");
        if (!tel.isBlank() && !"[]".equals(tel)) sb.append(" | 电话：").append(tel);
        if (!type.isBlank()) sb.append(" | 类型：").append(type);
        return sb.toString();
    }

    private static String text(JsonNode node, String field) {
        String value = node.path(field).asText("");
        return value.isBlank() ? "" : value.trim();
    }
}

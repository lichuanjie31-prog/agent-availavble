package com.youkeda.assistant.feature.travel.didi;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * 高德地图 API 客户端 —— 负责地理编码 + 公交路线规划。
 * <p>
 * 申请 Key：https://lbs.amap.com/ → 注册 → 创建应用 → 获取 Key
 * 配置到 application.properties 的 amap.api-key 即可。
 *
 * @see <a href="https://lbs.amap.com/api/webservice/summary">高德 Web 服务 API</a>
 */
@Component
public class TransitRouteClient {

    private static final Logger log = LoggerFactory.getLogger(TransitRouteClient.class);

    private static final String GEOCODE_URL = "https://restapi.amap.com/v3/geocode/geo";
    private static final String TRANSIT_URL = "https://restapi.amap.com/v3/direction/transit/integrated";

    private final String apiKey;
    private final RestClient restClient;

    public TransitRouteClient(
            @Value("${amap.api-key:}") String apiKey,
            RestClient.Builder restClientBuilder) {
        this.apiKey = apiKey;
        this.restClient = restClientBuilder.build();
        if (apiKey.isBlank()) {
            log.warn("高德地图 API Key 未配置（amap.api-key），公交路线查询将无法使用。");
        }
    }

    /**
     * 地理编码：将地址名称转换为经纬度坐标。
     */
    public JsonNode geocode(String address, String city) {
        if (apiKey.isBlank()) {
            throw new IllegalStateException("高德 API Key 未配置，请设置 amap.api-key");
        }

        try {
            JsonNode response = restClient.get()
                    .uri(uriBuilder -> {
                        var builder = uriBuilder
                                .path(GEOCODE_URL)
                                .queryParam("key", apiKey)
                                .queryParam("address", address)
                                .queryParam("output", "JSON");
                        if (city != null && !city.isBlank()) {
                            builder.queryParam("city", city);
                        }
                        return builder.build();
                    })
                    .retrieve()
                    .body(JsonNode.class);

            if (response == null) {
                log.error("地理编码返回空：{}", address);
                return null;
            }

            String status = response.path("status").asText();
            if (!"1".equals(status)) {
                log.error("地理编码失败：{}，status={}", address, status);
                return null;
            }

            JsonNode geocodes = response.path("geocodes");
            if (!geocodes.isArray() || geocodes.isEmpty()) {
                log.warn("未找到地址：{}", address);
                return null;
            }

            return geocodes.get(0);

        } catch (Exception e) {
            log.error("地理编码异常：{}", address, e);
            return null;
        }
    }

    /**
     * 公交/地铁路线规划。
     */
    public JsonNode planTransit(double originLng, double originLat,
                                 double destinationLng, double destinationLat,
                                 String city) {
        if (apiKey.isBlank()) {
            throw new IllegalStateException("高德 API Key 未配置，请设置 amap.api-key");
        }

        try {
            String origin = String.format("%.6f,%.6f", originLng, originLat);
            String destination = String.format("%.6f,%.6f", destinationLng, destinationLat);

            JsonNode response = restClient.get()
                    .uri(uriBuilder -> {
                        var builder = uriBuilder
                                .path(TRANSIT_URL)
                                .queryParam("key", apiKey)
                                .queryParam("origin", origin)
                                .queryParam("destination", destination)
                                .queryParam("strategy", 0)
                                .queryParam("nightflag", 0)
                                .queryParam("output", "JSON");
                        if (city != null && !city.isBlank()) {
                            builder.queryParam("city", city);
                        }
                        return builder.build();
                    })
                    .retrieve()
                    .body(JsonNode.class);

            if (response == null) {
                log.error("公交路线规划返回空");
                return null;
            }

            String status = response.path("status").asText();
            if (!"1".equals(status)) {
                String info = response.path("info").asText("未知错误");
                log.error("公交路线规划失败：status={}, info={}", status, info);
                return null;
            }

            return response;

        } catch (Exception e) {
            log.error("公交路线规划异常", e);
            return null;
        }
    }
}

package com.youkeda.assistant.infrastructure.mcp.didi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.youkeda.assistant.feature.travel.ride.DidiRideGateway;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/** 滴滴 Streamable HTTP MCP 的受控客户端。 */
@Component
@ConditionalOnProperty(name = "agent.didi.mcp.enabled", havingValue = "true")
public final class DidiMcpClient implements DidiRideGateway {

    private static final String JSON_RPC_VERSION = "2.0";

    private final DidiMcpProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final AtomicLong requestIds = new AtomicLong();

    public DidiMcpClient(
            DidiMcpProperties properties,
            ObjectMapper objectMapper,
            RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        validateConnectionConfiguration(properties);
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.getTimeout());
        requestFactory.setReadTimeout(properties.getTimeout());
        restClient = restClientBuilder.clone()
                .baseUrl(properties.getBaseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public String searchPlace(String keywords, String city, String location) {
        Map<String, Object> arguments = new LinkedHashMap<>();
        arguments.put("keywords", keywords);
        arguments.put("city", city);
        if (location != null) arguments.put("location", location);
        return callTool("maps_textsearch", arguments);
    }

    @Override
    public String estimateRide(
            String fromLng,
            String fromLat,
            String fromName,
            String toLng,
            String toLat,
            String toName) {
        return callTool("taxi_estimate", Map.of(
                "from_lng", fromLng,
                "from_lat", fromLat,
                "from_name", fromName,
                "to_lng", toLng,
                "to_lat", toLat,
                "to_name", toName));
    }

    @Override
    public String generateRideAppLink(
            String fromLng,
            String fromLat,
            String toLng,
            String toLat,
            String productCategory) {
        Map<String, Object> arguments = new LinkedHashMap<>();
        arguments.put("from_lng", fromLng);
        arguments.put("from_lat", fromLat);
        arguments.put("to_lng", toLng);
        arguments.put("to_lat", toLat);
        if (productCategory != null && !productCategory.isBlank()) {
            arguments.put("product_category", productCategory);
        }
        return callTool("taxi_generate_ride_app_link", arguments);
    }

    private String callTool(String toolName, Map<String, Object> arguments) {
        validateAccessKey(properties);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("name", toolName);
        params.put("arguments", arguments);
        params.put("_meta", Map.of("progressToken", requestIds.incrementAndGet()));
        Map<String, Object> request = Map.of(
                "jsonrpc", JSON_RPC_VERSION,
                "method", "tools/call",
                "id", requestIds.incrementAndGet(),
                "params", params);
        try {
            String body = restClient.post()
                    .uri(uriBuilder -> uriBuilder.path(normalizedEndpoint())
                            .queryParam("key", properties.getKey()).build())
                    .header(HttpHeaders.ACCEPT,
                            MediaType.APPLICATION_JSON_VALUE + ", text/event-stream")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(String.class);
            return parseResponse(body);
        } catch (RestClientResponseException error) {
            throw new DidiMcpException(
                    "滴滴 MCP 请求失败，HTTP " + error.getStatusCode().value(), error);
        } catch (DidiMcpException error) {
            throw error;
        } catch (Exception error) {
            throw new DidiMcpException("滴滴 MCP 服务暂时不可用", error);
        }
    }

    private String parseResponse(String body) throws Exception {
        if (body == null || body.isBlank()) {
            throw new DidiMcpException("滴滴 MCP 返回空响应");
        }
        JsonNode response = objectMapper.readTree(unwrapSse(body));
        JsonNode error = response.path("error");
        if (!error.isMissingNode()) {
            int code = error.path("code").asInt();
            String message = error.path("message").asText("未知错误");
            throw new DidiMcpException("滴滴 MCP 错误 " + code + "：" + message);
        }
        JsonNode result = response.path("result");
        if (result.isMissingNode()) {
            throw new DidiMcpException("滴滴 MCP 响应缺少 result");
        }
        String text = result.path("content").path(0).path("text").asText("");
        if (result.path("isError").asBoolean(false)) {
            throw new DidiMcpException(text.isBlank() ? "滴滴工具调用失败" : text);
        }
        JsonNode structured = result.path("structuredContent");
        if (!structured.isMissingNode() && !structured.isNull()) {
            ObjectNode rendered = objectMapper.createObjectNode();
            if (!text.isBlank()) rendered.put("message", text);
            rendered.set("structuredContent", structured);
            return rendered.toString();
        }
        return text.isBlank() ? result.toString() : text;
    }

    private String normalizedEndpoint() {
        String endpoint = properties.getEndpoint().trim();
        return endpoint.startsWith("/") ? endpoint : "/" + endpoint;
    }

    private static String unwrapSse(String body) {
        java.util.List<String> dataLines = body.lines()
                .filter(line -> line.startsWith("data:"))
                .map(line -> line.substring("data:".length()).trim())
                .filter(line -> !line.isBlank() && !"[DONE]".equals(line))
                .toList();
        if (dataLines.isEmpty()) return body;
        return dataLines.get(0);
    }

    private static void validateConnectionConfiguration(DidiMcpProperties properties) {
        if (properties.getBaseUrl() == null || properties.getBaseUrl().isBlank()) {
            throw new IllegalStateException("agent.didi.mcp.base-url 未配置");
        }
        if (properties.getEndpoint() == null || properties.getEndpoint().isBlank()) {
            throw new IllegalStateException("agent.didi.mcp.endpoint 未配置");
        }
        if (properties.getTimeout() == null || properties.getTimeout().isNegative()
                || properties.getTimeout().isZero()) {
            throw new IllegalStateException("agent.didi.mcp.timeout 必须大于 0");
        }
    }

    private static void validateAccessKey(DidiMcpProperties properties) {
        if (properties.getKey() == null || properties.getKey().isBlank()) {
            throw new DidiMcpException(
                    "DIDI_MCP_KEY 未配置，请在 IDEA 运行配置的环境变量中填写有效密钥");
        }
    }

    private static final class DidiMcpException extends RuntimeException {
        private DidiMcpException(String message) {
            super(message);
        }

        private DidiMcpException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}

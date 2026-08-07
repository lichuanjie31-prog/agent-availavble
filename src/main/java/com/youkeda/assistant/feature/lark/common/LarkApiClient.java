package com.youkeda.assistant.feature.lark.common;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

/**
 * 飞书 OpenAPI 通用调用客户端。
 */
@Component
public class LarkApiClient {

    private static final Logger log = LoggerFactory.getLogger(LarkApiClient.class);

    private final LarkTokenProvider tokenProvider;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public LarkApiClient(LarkClientConfig config,
                         LarkTokenProvider tokenProvider,
                         RestClient.Builder restClientBuilder,
                         ObjectMapper objectMapper) {
        this.tokenProvider = tokenProvider;
        this.objectMapper = objectMapper;
        this.restClient = restClientBuilder.clone()
                .baseUrl(config.getBaseUrl())
                .build();
    }

    public String post(String path, Object requestBody) {
        return post(path, requestBody, null);
    }

    public String post(String path, Object requestBody, Map<String, String> queryParams) {
        String token = tokenProvider.getTenantAccessToken();
        try {
            String body = restClient.post()
                    .uri(uriBuilder -> {
                        uriBuilder.path(path);
                        if (queryParams != null) {
                            queryParams.forEach(uriBuilder::queryParam);
                        }
                        return uriBuilder.build();
                    })
                    .header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json; charset=utf-8")
                    .body(requestBody)
                    .retrieve()
                    .body(String.class);
            return assertSuccess(body, path);
        } catch (LarkApiException error) {
            throw error;
        } catch (Exception error) {
            throw new LarkApiException("飞书 API 请求失败 [" + path + "]: " + error.getMessage(), error);
        }
    }

    public String get(String path, Map<String, String> queryParams) {
        String token = tokenProvider.getTenantAccessToken();
        try {
            String body = restClient.get()
                    .uri(uriBuilder -> {
                        uriBuilder.path(path);
                        if (queryParams != null) {
                            queryParams.forEach(uriBuilder::queryParam);
                        }
                        return uriBuilder.build();
                    })
                    .header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json; charset=utf-8")
                    .retrieve()
                    .body(String.class);
            return assertSuccess(body, path);
        } catch (LarkApiException error) {
            throw error;
        } catch (Exception error) {
            throw new LarkApiException("飞书 API 请求失败 [" + path + "]: " + error.getMessage(), error);
        }
    }

    private String assertSuccess(String body, String path) throws Exception {
        if (body == null || body.isBlank()) {
            throw new LarkApiException("飞书 API 返回空响应 [" + path + "]");
        }
        JsonNode response = objectMapper.readTree(body);
        int code = response.path("code").asInt(0);
        if (code != 0) {
            String msg = response.path("msg").asText("未知错误");
            throw new LarkApiException("飞书 API 错误 [" + path + "] code=" + code + ", msg=" + msg);
        }
        return body;
    }
}

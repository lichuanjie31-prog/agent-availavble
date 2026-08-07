package com.youkeda.assistant.feature.lark.common;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.Map;

/**
 * 获取并缓存飞书 tenant_access_token。
 *
 * <p>token 默认有效期 2 小时，提前 5 分钟刷新，避免边界失效。
 */
@Component
public class LarkTokenProvider {

    private static final Logger log = LoggerFactory.getLogger(LarkTokenProvider.class);
    private static final String TOKEN_PATH = "/open-apis/auth/v3/tenant_access_token/internal";
    private static final long REFRESH_MARGIN_SECONDS = 300;

    private final LarkClientConfig config;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    private volatile String cachedToken;
    private volatile Instant expireAt = Instant.MIN;
    private final Object lock = new Object();

    public LarkTokenProvider(LarkClientConfig config,
                             RestClient.Builder restClientBuilder,
                             ObjectMapper objectMapper) {
        this.config = config;
        this.objectMapper = objectMapper;
        this.restClient = restClientBuilder.clone()
                .baseUrl(config.getBaseUrl())
                .build();
    }

    public String getTenantAccessToken() {
        if (cachedToken != null && Instant.now().isBefore(expireAt)) {
            return cachedToken;
        }
        synchronized (lock) {
            if (cachedToken != null && Instant.now().isBefore(expireAt)) {
                return cachedToken;
            }
            return fetchToken();
        }
    }

    private String fetchToken() {
        if (!config.credentialsAvailable()) {
            throw new IllegalStateException("飞书 app-id / app-secret 未配置");
        }
        Map<String, String> request = Map.of(
                "app_id", config.getAppId(),
                "app_secret", config.getAppSecret());
        try {
            String body = restClient.post()
                    .uri(TOKEN_PATH)
                    .header("Content-Type", "application/json; charset=utf-8")
                    .body(request)
                    .retrieve()
                    .body(String.class);
            JsonNode response = objectMapper.readTree(body);
            int code = response.path("code").asInt(-1);
            if (code != 0) {
                String msg = response.path("msg").asText("未知错误");
                throw new LarkApiException("获取飞书 token 失败: " + msg);
            }
            String token = response.path("tenant_access_token").asText();
            int expireSeconds = response.path("expire").asInt(0);
            if (token == null || token.isBlank() || expireSeconds <= 0) {
                throw new LarkApiException("飞书 token 响应异常");
            }
            cachedToken = token;
            expireAt = Instant.now().plusSeconds(expireSeconds - REFRESH_MARGIN_SECONDS);
            log.info("飞书 tenant_access_token 已刷新，有效期 {} 秒", expireSeconds);
            return token;
        } catch (LarkApiException error) {
            throw error;
        } catch (Exception error) {
            throw new LarkApiException("获取飞书 token 异常: " + error.getMessage(), error);
        }
    }
}

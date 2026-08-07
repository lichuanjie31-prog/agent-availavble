package com.youkeda.assistant.infrastructure.mcp.notion.oauth;

import com.fasterxml.jackson.databind.JsonNode;
import com.youkeda.assistant.infrastructure.mcp.notion.NotionMcpProperties;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Component
public final class NotionOAuthClient {
    private final RestClient client;
    private final NotionMcpProperties properties;

    public NotionOAuthClient(RestClient.Builder builder, NotionMcpProperties properties) {
        this.properties = properties;
        this.client = builder.clone().baseUrl(properties.getBaseUrl()).build();
    }

    public ClientRegistration register() {
        JsonNode response = client.post().uri("/register")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "client_name", properties.getClientName(),
                        "redirect_uris", List.of(properties.getRedirectUri()),
                        "grant_types", List.of("authorization_code", "refresh_token"),
                        "response_types", List.of("code"),
                        "token_endpoint_auth_method", "none"))
                .retrieve().body(JsonNode.class);
        if (response == null || response.path("client_id").asText().isBlank()) {
            throw new IllegalStateException("Notion OAuth 客户端注册失败");
        }
        return new ClientRegistration(response.path("client_id").asText(),
                response.path("client_secret").asText(""));
    }

    public TokenResponse exchange(String code, String verifier, String redirectUri,
                                  String clientId, String clientSecret) {
        MultiValueMap<String, String> form = baseForm(clientId, clientSecret);
        form.add("grant_type", "authorization_code");
        form.add("code", code);
        form.add("code_verifier", verifier);
        form.add("redirect_uri", redirectUri);
        return token(form);
    }

    public TokenResponse refresh(String refreshToken, String clientId, String clientSecret) {
        MultiValueMap<String, String> form = baseForm(clientId, clientSecret);
        form.add("grant_type", "refresh_token");
        form.add("refresh_token", refreshToken);
        return token(form);
    }

    private TokenResponse token(MultiValueMap<String, String> form) {
        JsonNode response = client.post().uri("/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form).retrieve().body(JsonNode.class);
        if (response == null || response.path("access_token").asText().isBlank()) {
            throw new IllegalStateException("Notion OAuth 令牌获取失败");
        }
        return new TokenResponse(response.path("access_token").asText(),
                response.path("refresh_token").asText(""),
                response.path("expires_in").asLong(3600),
                response.path("workspace_name").asText("Notion"));
    }

    private static MultiValueMap<String, String> baseForm(String clientId, String secret) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", clientId);
        if (secret != null && !secret.isBlank()) form.add("client_secret", secret);
        return form;
    }

    public record ClientRegistration(String clientId, String clientSecret) { }
    public record TokenResponse(String accessToken, String refreshToken,
                                long expiresInSeconds, String workspaceName) { }
}

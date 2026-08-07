package com.youkeda.assistant.infrastructure.mcp.notion;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@ConfigurationProperties(prefix = "agent.note.notion")
public class NotionMcpProperties {
    private boolean enabled = true;
    private String baseUrl = "https://mcp.notion.com";
    private String endpoint = "/mcp";
    private String redirectUri = "http://127.0.0.1:8080/api/note-connections/notion/callback";
    private String clientName = "A WeChat Assistant";
    private String tokenSecret = "";
    private Duration timeout = Duration.ofSeconds(30);
    private Duration stateTtl = Duration.ofMinutes(10);
    private int connectionAttempts = 3;
    private Duration retryDelay = Duration.ofSeconds(1);
    private String proxyHost = "";
    private int proxyPort;

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
    public String getEndpoint() { return endpoint; }
    public void setEndpoint(String endpoint) { this.endpoint = endpoint; }
    public String getRedirectUri() { return redirectUri; }
    public void setRedirectUri(String redirectUri) { this.redirectUri = redirectUri; }
    public String getClientName() { return clientName; }
    public void setClientName(String clientName) { this.clientName = clientName; }
    public String getTokenSecret() { return tokenSecret; }
    public void setTokenSecret(String tokenSecret) { this.tokenSecret = tokenSecret; }
    public Duration getTimeout() { return timeout; }
    public void setTimeout(Duration timeout) { this.timeout = timeout; }
    public Duration getStateTtl() { return stateTtl; }
    public void setStateTtl(Duration stateTtl) { this.stateTtl = stateTtl; }
    public int getConnectionAttempts() { return connectionAttempts; }
    public void setConnectionAttempts(int connectionAttempts) {
        this.connectionAttempts = Math.max(1, Math.min(connectionAttempts, 5));
    }
    public Duration getRetryDelay() { return retryDelay; }
    public void setRetryDelay(Duration retryDelay) {
        this.retryDelay = retryDelay == null || retryDelay.isNegative()
                ? Duration.ofSeconds(1) : retryDelay;
    }
    public String getProxyHost() { return proxyHost; }
    public void setProxyHost(String proxyHost) { this.proxyHost = proxyHost == null ? "" : proxyHost; }
    public int getProxyPort() { return proxyPort; }
    public void setProxyPort(int proxyPort) { this.proxyPort = proxyPort; }
}

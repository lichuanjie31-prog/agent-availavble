package com.youkeda.assistant.infrastructure.mcp.notion.oauth;

import com.youkeda.assistant.feature.note.port.NoteAccountPort;
import com.youkeda.assistant.infrastructure.mcp.notion.NotionMcpProperties;
import com.youkeda.assistant.infrastructure.mcp.notion.security.NoteTokenCipher;
import com.youkeda.assistant.infrastructure.persistence.note.connection.NotionConnectionEntity;
import com.youkeda.assistant.infrastructure.persistence.note.connection.NotionConnectionRepository;
import com.youkeda.assistant.infrastructure.persistence.note.oauth.NotionOAuthStateEntity;
import com.youkeda.assistant.infrastructure.persistence.note.oauth.NotionOAuthStateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.LocalDateTime;
import java.util.OptionalLong;

@Service
public class NotionOAuthService implements NoteAccountPort {
    private static final long EXPIRY_SAFETY_SECONDS = 60;
    private final NotionOAuthClient oauthClient;
    private final NotionMcpProperties properties;
    private final NoteTokenCipher cipher;
    private final NotionConnectionRepository connections;
    private final NotionOAuthStateRepository states;

    public NotionOAuthService(NotionOAuthClient oauthClient, NotionMcpProperties properties,
                              NoteTokenCipher cipher, NotionConnectionRepository connections,
                              NotionOAuthStateRepository states) {
        this.oauthClient = oauthClient;
        this.properties = properties;
        this.cipher = cipher;
        this.connections = connections;
        this.states = states;
    }

    @Override
    @Transactional
    public String createAuthorizationUrl(String userId) {
        requireEnabled();
        NotionOAuthClient.ClientRegistration registration = oauthClient.register();
        String verifier = PkceSupport.randomUrlToken(48);
        String state = PkceSupport.randomUrlToken(32);
        NotionOAuthStateEntity pending = new NotionOAuthStateEntity();
        pending.setState(state);
        pending.setUserId(userId);
        pending.setCodeVerifier(cipher.encrypt(verifier));
        pending.setClientId(registration.clientId());
        pending.setClientSecret(cipher.encrypt(registration.clientSecret()));
        pending.setRedirectUri(properties.getRedirectUri());
        pending.setExpiresAt(LocalDateTime.now().plus(properties.getStateTtl()));
        states.save(pending);
        return UriComponentsBuilder.fromHttpUrl(properties.getBaseUrl() + "/authorize")
                .queryParam("response_type", "code")
                .queryParam("client_id", registration.clientId())
                .queryParam("redirect_uri", properties.getRedirectUri())
                .queryParam("scope", "default")
                .queryParam("state", state)
                .queryParam("code_challenge", PkceSupport.challenge(verifier))
                .queryParam("code_challenge_method", "S256")
                .queryParam("prompt", "consent")
                .build().encode().toUriString();
    }

    @Transactional
    public void completeAuthorization(String state, String code) {
        NotionOAuthStateEntity pending = states.findById(state)
                .orElseThrow(() -> new IllegalArgumentException("连接请求不存在或已使用"));
        states.delete(pending);
        if (pending.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("连接请求已过期，请回到微信重新发送“连接 Notion”");
        }
        String secret = cipher.decrypt(pending.getClientSecret());
        NotionOAuthClient.TokenResponse token = oauthClient.exchange(code,
                cipher.decrypt(pending.getCodeVerifier()), pending.getRedirectUri(),
                pending.getClientId(), secret);
        NotionConnectionEntity connection = connections.findById(pending.getUserId())
                .orElseGet(NotionConnectionEntity::new);
        connection.setUserId(pending.getUserId());
        connection.setClientId(pending.getClientId());
        connection.setClientSecret(cipher.encrypt(secret));
        applyToken(connection, token);
        connection.setConnected(true);
        connection.setUpdatedAt(LocalDateTime.now());
        connections.save(connection);
    }

    @Override
    public ConnectionStatus status(String userId) {
        return connections.findById(userId)
                .filter(NotionConnectionEntity::isConnected)
                .map(value -> new ConnectionStatus(true, value.getWorkspaceName(),
                        value.getDatabaseUrl()))
                .orElseGet(() -> new ConnectionStatus(false, "", ""));
    }

    @Override
    @Transactional
    public void disconnect(String userId) {
        connections.findById(userId).ifPresent(value -> {
            value.setConnected(false);
            value.setAccessToken("");
            value.setRefreshToken("");
            value.setUpdatedAt(LocalDateTime.now());
            connections.save(value);
        });
    }

    @Override
    public OptionalLong lastExportedMessageId(String userId) {
        return connections.findById(userId).map(NotionConnectionEntity::getLastExportedMessageId)
                .map(OptionalLong::of).orElseGet(OptionalLong::empty);
    }

    @Override
    @Transactional
    public void markExported(String userId, long messageId) {
        NotionConnectionEntity connection = requiredConnection(userId);
        connection.setLastExportedMessageId(messageId);
        connection.setUpdatedAt(LocalDateTime.now());
        connections.save(connection);
    }

    @Transactional
    public synchronized ConnectionAccess access(String userId) {
        NotionConnectionEntity connection = requiredConnection(userId);
        if (connection.getTokenExpiresAt() != null
                && !connection.getTokenExpiresAt().isAfter(LocalDateTime.now()
                .plusSeconds(EXPIRY_SAFETY_SECONDS))) {
            NotionOAuthClient.TokenResponse token = oauthClient.refresh(
                    cipher.decrypt(connection.getRefreshToken()), connection.getClientId(),
                    cipher.decrypt(connection.getClientSecret()));
            applyToken(connection, token);
            connection.setUpdatedAt(LocalDateTime.now());
            connections.save(connection);
        }
        return new ConnectionAccess(cipher.decrypt(connection.getAccessToken()),
                connection.getDataSourceId(), connection.getDatabaseUrl());
    }

    @Transactional
    public void bindDatabase(String userId, String dataSourceId, String databaseUrl) {
        NotionConnectionEntity connection = requiredConnection(userId);
        connection.setDataSourceId(dataSourceId);
        connection.setDatabaseUrl(databaseUrl);
        connection.setUpdatedAt(LocalDateTime.now());
        connections.save(connection);
    }

    private NotionConnectionEntity requiredConnection(String userId) {
        return connections.findById(userId).filter(NotionConnectionEntity::isConnected)
                .orElseThrow(() -> new IllegalStateException("尚未连接 Notion"));
    }

    private void applyToken(NotionConnectionEntity connection,
                            NotionOAuthClient.TokenResponse token) {
        connection.setAccessToken(cipher.encrypt(token.accessToken()));
        if (!token.refreshToken().isBlank()) {
            connection.setRefreshToken(cipher.encrypt(token.refreshToken()));
        }
        connection.setTokenExpiresAt(LocalDateTime.now()
                .plusSeconds(Math.max(60, token.expiresInSeconds())));
        connection.setWorkspaceName(token.workspaceName());
    }

    private void requireEnabled() {
        if (!properties.isEnabled()) throw new IllegalStateException("Notion 笔记功能未启用");
        if (!properties.getRedirectUri().startsWith("https://")
                && !properties.getRedirectUri().startsWith("http://127.0.0.1")
                && !properties.getRedirectUri().startsWith("http://localhost")) {
            throw new IllegalStateException("NOTION_REDIRECT_URI 必须使用 HTTPS");
        }
    }

    public record ConnectionAccess(String accessToken, String dataSourceId, String databaseUrl) { }
}

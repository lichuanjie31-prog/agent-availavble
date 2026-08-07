package com.youkeda.assistant.infrastructure.mcp.browser.runtime;

import com.youkeda.assistant.infrastructure.mcp.browser.client.BrowserMcpClient;
import com.youkeda.assistant.infrastructure.mcp.browser.client.BrowserMcpClientFactory;
import com.youkeda.assistant.infrastructure.mcp.browser.config.BrowserProperties;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.time.Instant;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

@Component
public class BrowserRuntime {
    private static final Logger log = LoggerFactory.getLogger(BrowserRuntime.class);
    private final BrowserProperties properties;
    private final BrowserSecurityPolicy securityPolicy;
    private final BrowserMcpClientFactory clientFactory;
    private final ChromeSnapshotParser snapshotParser = new ChromeSnapshotParser();
    private final BrowserVerificationDetector verificationDetector =
            new BrowserVerificationDetector();
    private final ExecutorService executor;
    private final Map<String, Session> sessions = new HashMap<>();

    public BrowserRuntime(
            BrowserProperties properties,
            BrowserSecurityPolicy securityPolicy,
            BrowserMcpClientFactory clientFactory) {
        this.properties = properties;
        this.securityPolicy = securityPolicy;
        this.clientFactory = clientFactory;
        this.executor = Executors.newSingleThreadExecutor(
                Thread.ofPlatform().name("chrome-devtools-mcp-worker").factory());
    }

    public BrowserOperation open(String userId, String rawUrl) {
        return submit(() -> {
            URI url = securityPolicy.validateNavigationUrl(rawUrl);
            BrowserMcpClient client = session(userId).client();
            client.callTool("navigate_page", Map.of(
                    "type", "url",
                    "url", url.toString(),
                    "timeout", properties.getNavigationTimeout().toMillis()),
                    properties.getNavigationTimeout().plusSeconds(5));
            return capture("打开网页", client, null);
        });
    }

    public BrowserOperation clickText(String userId, String text, Integer occurrence) {
        requireText(text, "点击文本");
        int requestedOccurrence = occurrence == null ? 1 : occurrence;
        if (requestedOccurrence < 1 || requestedOccurrence > 100) {
            throw new IllegalArgumentException("同名元素序号需要在 1 到 100 之间");
        }
        return submit(() -> {
            BrowserMcpClient client = requireSession(userId).client();
            String snapshot = client.callTool("take_snapshot", Map.of("verbose", false));
            String uid = snapshotParser.uidByName(snapshot, text.trim(), requestedOccurrence);
            String updatedSnapshot = client.callTool("click", Map.of(
                    "uid", uid, "includeSnapshot", true));
            return capture("点击“" + text.trim() + "”", client, updatedSnapshot);
        });
    }

    public BrowserOperation fillLabel(String userId, String label, String value) {
        requireText(label, "输入框标签");
        if (value == null || value.length() > 10_000) {
            throw new IllegalArgumentException("填写内容为空或过长");
        }
        return submit(() -> {
            BrowserMcpClient client = requireSession(userId).client();
            String snapshot = client.callTool("take_snapshot", Map.of("verbose", false));
            String uid = snapshotParser.formUid(snapshot, label.trim());
            String updatedSnapshot = client.callTool("fill", Map.of(
                    "uid", uid, "value", value, "includeSnapshot", true));
            return capture("填写“" + label.trim() + "”", client, updatedSnapshot);
        });
    }

    public BrowserOperation readPage(String userId) {
        return submit(() -> capture("读取页面", requireSession(userId).client(), null));
    }

    public BrowserOperation goBack(String userId) {
        return submit(() -> {
            BrowserMcpClient client = requireSession(userId).client();
            client.callTool("navigate_page", Map.of(
                    "type", "back", "timeout", properties.getNavigationTimeout().toMillis()),
                    properties.getNavigationTimeout());
            return capture("返回上一页", client, null);
        });
    }

    public BrowserOperation close(String userId) {
        return submit(() -> {
            Session session = requireSession(userId);
            BrowserOperation operation = capture("关闭浏览器会话", session.client(), null);
            sessions.remove(userId);
            session.close();
            return operation;
        });
    }

    private Session session(String userId) {
        validateUserId(userId);
        cleanupExpiredSessions();
        Session existing = sessions.get(userId);
        if (existing != null && existing.client().isAlive()) return existing.touch();
        if (existing != null) {
            existing.close();
            sessions.remove(userId);
        }
        Session created = new Session(clientFactory.create());
        sessions.put(userId, created);
        return created;
    }

    private Session requireSession(String userId) {
        validateUserId(userId);
        cleanupExpiredSessions();
        Session session = sessions.get(userId);
        if (session == null) {
            throw new IllegalStateException("当前用户没有浏览器会话，请先打开网页");
        }
        return session.touch();
    }

    private BrowserOperation capture(
            String action, BrowserMcpClient client, String availableSnapshot) {
        String snapshot = containsRootPage(availableSnapshot)
                ? availableSnapshot
                : client.callTool("take_snapshot", Map.of("verbose", false));
        ChromeSnapshotParser.BrowserPage page =
                snapshotParser.page(snapshot, properties.getMaxPageText());
        URI finalUrl = securityPolicy.validateObservedUrl(page.url());
        byte[] screenshot = captureScreenshot(client);
        boolean humanVerificationRequired = verificationDetector.requiresHuman(
                finalUrl.toString(), page.title(), page.text());
        boolean authenticationRequired = verificationDetector.requiresAuthentication(
                page.title(), page.text());
        return new BrowserOperation(
                action, finalUrl.toString(), page.title(), page.text(), screenshot,
                humanVerificationRequired, authenticationRequired);
    }

    private static byte[] captureScreenshot(BrowserMcpClient client) {
        try {
            return client.callToolForImage("take_screenshot", Map.of(
                    "format", "png", "fullPage", false));
        } catch (RuntimeException exception) {
            log.warn("浏览器截图不可用，继续返回页面状态: {}", exception.getMessage());
            return new byte[0];
        }
    }

    private static boolean containsRootPage(String snapshot) {
        return snapshot != null && snapshot.contains("RootWebArea") && snapshot.contains("url=\"");
    }

    private void cleanupExpiredSessions() {
        Instant now = Instant.now();
        Iterator<Session> iterator = sessions.values().iterator();
        while (iterator.hasNext()) {
            Session session = iterator.next();
            if (session.expired(now, properties.getSessionTimeout())) {
                session.close();
                iterator.remove();
            }
        }
    }

    private <T> T submit(Supplier<T> task) {
        try {
            return CompletableFuture.supplyAsync(task, executor).join();
        } catch (CompletionException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof RuntimeException runtimeException) throw runtimeException;
            throw new IllegalStateException("浏览器 MCP 操作失败", cause);
        }
    }

    private static void validateUserId(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("缺少可信用户身份");
        }
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank() || value.length() > 500) {
            throw new IllegalArgumentException(field + "为空或过长");
        }
    }

    @PreDestroy
    public void shutdown() {
        try {
            submit(() -> {
                sessions.values().forEach(Session::close);
                sessions.clear();
                return null;
            });
        } finally {
            executor.shutdown();
        }
    }

    private static final class Session implements AutoCloseable {
        private final BrowserMcpClient client;
        private Instant lastAccessedAt = Instant.now();

        private Session(BrowserMcpClient client) {
            this.client = client;
        }

        private BrowserMcpClient client() {
            return client;
        }

        private Session touch() {
            lastAccessedAt = Instant.now();
            return this;
        }

        private boolean expired(Instant now, java.time.Duration timeout) {
            return lastAccessedAt.plus(timeout).isBefore(now);
        }

        @Override
        public void close() {
            client.close();
        }
    }
}

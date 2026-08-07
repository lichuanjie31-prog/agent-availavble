package com.youkeda.assistant.infrastructure.mcp.notion.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.infrastructure.mcp.notion.NotionMcpProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;

import javax.net.ssl.SSLException;
import java.io.InterruptedIOException;
import java.net.SocketException;
import java.net.URI;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

/** Notion Streamable HTTP MCP 客户端，显式控制初始化版本和会话头。 */
@Component
public final class NotionMcpClient {
    private static final Logger log = LoggerFactory.getLogger(NotionMcpClient.class);
    private final NotionMcpProperties properties;
    private final ObjectMapper objectMapper;

    public NotionMcpClient(NotionMcpProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public Session connect(String accessToken) {
        RuntimeException lastFailure = null;
        for (int attempt = 1; attempt <= properties.getConnectionAttempts(); attempt++) {
            Session session = new Session(httpClient(), objectMapper,
                    endpointUri(), accessToken, properties);
            try {
                session.initialize();
                return session;
            } catch (RuntimeException failure) {
                session.close();
                lastFailure = failure;
                if (!isTransientNetworkFailure(failure)
                        || attempt == properties.getConnectionAttempts()) break;
                log.warn("Notion MCP 网络握手失败，第 {}/{} 次重试: {}", attempt,
                        properties.getConnectionAttempts(), rootMessage(failure));
                pauseBeforeRetry();
            }
        }
        throw new IllegalStateException("Notion MCP 连接失败：" + rootMessage(lastFailure),
                lastFailure);
    }

    private OkHttpClient httpClient() {
        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .connectTimeout(properties.getTimeout())
                .readTimeout(properties.getTimeout())
                .writeTimeout(properties.getTimeout())
                .retryOnConnectionFailure(true);
        if (!properties.getProxyHost().isBlank() && properties.getProxyPort() > 0) {
            builder.proxy(new Proxy(Proxy.Type.HTTP, new InetSocketAddress(
                    properties.getProxyHost(), properties.getProxyPort())));
        }
        return builder.build();
    }

    private URI endpointUri() {
        String base = properties.getBaseUrl().replaceFirst("/+$", "");
        String endpoint = properties.getEndpoint().startsWith("/")
                ? properties.getEndpoint() : "/" + properties.getEndpoint();
        return URI.create(base + endpoint);
    }

    private void pauseBeforeRetry() {
        try {
            Thread.sleep(properties.getRetryDelay());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Notion MCP 连接被中断", interrupted);
        }
    }

    static String rootMessage(Throwable failure) {
        if (failure == null) return "unknown error";
        Throwable root = failure;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        String message = root.getMessage();
        return root.getClass().getSimpleName() + (message == null ? "" : ": " + message);
    }

    static boolean isTransientNetworkFailure(Throwable failure) {
        Throwable current = failure;
        while (current != null) {
            if (current instanceof SocketException || current instanceof SSLException
                    || current instanceof InterruptedIOException) return true;
            current = current.getCause();
        }
        return false;
    }

    public static final class Session implements AutoCloseable {
        private static final String PROTOCOL_VERSION = "2025-06-18";
        private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
        private final OkHttpClient client;
        private final ObjectMapper mapper;
        private final URI endpoint;
        private final String accessToken;
        private final NotionMcpProperties properties;
        private final AtomicLong ids = new AtomicLong();
        private String sessionId = "";
        private String negotiatedVersion = PROTOCOL_VERSION;

        private Session(OkHttpClient client, ObjectMapper mapper, URI endpoint,
                        String accessToken, NotionMcpProperties properties) {
            this.client = client;
            this.mapper = mapper;
            this.endpoint = endpoint;
            this.accessToken = accessToken;
            this.properties = properties;
        }

        private void initialize() {
            Map<String, Object> params = new LinkedHashMap<>();
            params.put("protocolVersion", PROTOCOL_VERSION);
            params.put("capabilities", Map.of());
            params.put("clientInfo", Map.of("name", "aaagujia", "version", "1.0.0"));
            Response response = request("initialize", params, false);
            negotiatedVersion = response.result().path("protocolVersion")
                    .asText(PROTOCOL_VERSION);
            notifyInitialized();
        }

        public Set<String> tools() {
            JsonNode result = request("tools/list", Map.of(), true).result();
            return java.util.stream.StreamSupport.stream(
                            result.path("tools").spliterator(), false)
                    .map(tool -> tool.path("name").asText())
                    .filter(name -> !name.isBlank())
                    .collect(Collectors.toUnmodifiableSet());
        }

        public String call(String name, Map<String, Object> arguments) {
            JsonNode result = request("tools/call",
                    Map.of("name", name, "arguments", arguments), true).result();
            String text = java.util.stream.StreamSupport.stream(
                            result.path("content").spliterator(), false)
                    .filter(content -> "text".equals(content.path("type").asText()))
                    .map(content -> content.path("text").asText())
                    .collect(Collectors.joining("\n"));
            if (result.path("isError").asBoolean(false)) {
                throw new IllegalStateException(text.isBlank()
                        ? "Notion MCP 工具调用失败" : text);
            }
            JsonNode structured = result.path("structuredContent");
            if (!structured.isMissingNode() && !structured.isNull()) {
                String rendered = structured.toString();
                return text.isBlank() ? rendered : text + "\n" + rendered;
            }
            return text;
        }

        private Response request(String method, Map<String, Object> params,
                                 boolean initialized) {
            long id = ids.incrementAndGet();
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("jsonrpc", "2.0");
            payload.put("id", id);
            payload.put("method", method);
            payload.put("params", params);
            HttpPayload response = send(payload, initialized);
            JsonNode body = parseBody(response.body());
            JsonNode error = body.path("error");
            if (!error.isMissingNode()) {
                throw new IllegalStateException("Notion MCP " + error.path("code").asText()
                        + "：" + error.path("message").asText("未知错误"));
            }
            JsonNode result = body.path("result");
            if (result.isMissingNode()) throw new IllegalStateException("Notion MCP 响应缺少 result");
            return new Response(result);
        }

        private void notifyInitialized() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("jsonrpc", "2.0");
            payload.put("method", "notifications/initialized");
            send(payload, true);
        }

        private HttpPayload send(Map<String, Object> payload, boolean initialized) {
            try {
                Request.Builder request = new Request.Builder().url(endpoint.toString())
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Accept", "application/json, text/event-stream")
                        .post(RequestBody.create(mapper.writeValueAsString(payload), JSON));
                if (initialized) request.header("MCP-Protocol-Version", negotiatedVersion);
                if (!sessionId.isBlank()) request.header("Mcp-Session-Id", sessionId);
                try (okhttp3.Response response = client.newCall(request.build()).execute()) {
                    String receivedSession = response.header("Mcp-Session-Id", "");
                    if (!receivedSession.isBlank()) sessionId = receivedSession;
                    String body = response.body() == null ? "" : response.body().string();
                    if (response.code() == 401 || response.code() == 403) {
                        throw new IllegalStateException("Notion 授权已失效，请断开后重新连接");
                    }
                    if (!response.isSuccessful()) {
                        throw new IllegalStateException("Notion MCP HTTP " + response.code()
                                + "：" + abbreviate(body));
                    }
                    return new HttpPayload(body);
                }
            } catch (RuntimeException runtime) {
                throw runtime;
            } catch (Exception failure) {
                throw new IllegalStateException("Notion MCP 请求失败", failure);
            }
        }

        private JsonNode parseBody(String body) {
            try {
                if (body == null || body.isBlank()) return mapper.createObjectNode();
                if (body.stripLeading().startsWith("{")) return mapper.readTree(body);
                for (String line : body.lines().toList()) {
                    if (line.startsWith("data:")) return mapper.readTree(line.substring(5).trim());
                }
                throw new IllegalStateException("Notion MCP 返回了无法识别的响应");
            } catch (RuntimeException runtime) {
                throw runtime;
            } catch (Exception failure) {
                throw new IllegalStateException("无法解析 Notion MCP 响应", failure);
            }
        }

        private static String abbreviate(String body) {
            String value = body == null ? "" : body.replaceAll("\\s+", " ").trim();
            return value.length() <= 300 ? value : value.substring(0, 300) + "...";
        }

        @Override public void close() {
            // Notion 会自动回收短会话；不在成功写入后追加可能掩盖结果的网络请求。
        }

        private record Response(JsonNode result) { }
        private record HttpPayload(String body) { }
    }
}

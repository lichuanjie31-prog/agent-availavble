package com.youkeda.assistant.infrastructure.mcp.browser.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.infrastructure.mcp.browser.config.BrowserProperties;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;

/** 一个会话独占的 Chrome DevTools MCP stdio 客户端。 */
public final class BrowserMcpClient implements AutoCloseable {
    private static final String PROTOCOL_VERSION = "2024-11-05";
    private static final java.util.List<String> BLOCKED_HOST_PATTERNS = java.util.List.of(
            "localhost", "*.localhost", "0.0.0.0", "127.*", "10.*", "192.168.*", "169.254.*",
            "172.16.*", "172.17.*", "172.18.*", "172.19.*", "172.20.*", "172.21.*",
            "172.22.*", "172.23.*", "172.24.*", "172.25.*", "172.26.*", "172.27.*",
            "172.28.*", "172.29.*", "172.30.*", "172.31.*", "[\\:\\:1]");

    private final Process process;
    private final BufferedReader reader;
    private final BufferedWriter writer;
    private final ObjectMapper objectMapper;
    private final Duration timeout;
    private final AtomicLong requestIds = new AtomicLong();

    private BrowserMcpClient(
            Process process, ObjectMapper objectMapper, Duration timeout) {
        this.process = process;
        this.objectMapper = objectMapper;
        this.timeout = timeout;
        this.reader = new BufferedReader(new InputStreamReader(
                process.getInputStream(), StandardCharsets.UTF_8));
        this.writer = new BufferedWriter(new OutputStreamWriter(
                process.getOutputStream(), StandardCharsets.UTF_8));
        Thread.ofVirtual().name("browser-mcp-stderr").start(() -> {
            try (var errors = process.getErrorStream()) {
                errors.transferTo(java.io.OutputStream.nullOutputStream());
            } catch (IOException ignored) {
                // 进程退出时错误流会同步关闭。
            }
        });
    }

    static BrowserMcpClient start(BrowserProperties properties, ObjectMapper objectMapper) {
        validate(properties);
        try {
            Process process = new ProcessBuilder(processCommand(properties)).start();
            BrowserMcpClient client = new BrowserMcpClient(
                    process, objectMapper, properties.getActionTimeout());
            client.initialize(properties.getStartupTimeout());
            return client;
        } catch (IOException exception) {
            throw new IllegalStateException("无法启动 Chrome DevTools MCP，请确认 Node.js 与 npx 已安装", exception);
        }
    }

    public String callTool(String name, Map<String, Object> arguments) {
        return callTool(name, arguments, timeout);
    }

    public String callTool(String name, Map<String, Object> arguments, Duration requestTimeout) {
        JsonNode result = callToolResult(name, arguments, requestTimeout);
        return contentText(result, "");
    }

    public byte[] callToolForImage(String name, Map<String, Object> arguments) {
        JsonNode result = callToolResult(name, arguments, timeout);
        for (JsonNode content : result.path("content")) {
            if ("image".equals(content.path("type").asText())) {
                String data = content.path("data").asText();
                if (!data.isBlank()) return Base64.getDecoder().decode(data);
            }
        }
        throw new IllegalStateException("Chrome DevTools MCP 截图响应缺少图片");
    }

    public boolean isAlive() {
        return process.isAlive();
    }

    private JsonNode callToolResult(
            String name, Map<String, Object> arguments, Duration requestTimeout) {
        JsonNode result = request(
                "tools/call", Map.of("name", name, "arguments", arguments), requestTimeout);
        if (result.path("isError").asBoolean(false)) {
            throw new IllegalStateException(contentText(result, "Chrome DevTools MCP 工具执行失败"));
        }
        return result;
    }

    private void initialize(Duration startupTimeout) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("protocolVersion", PROTOCOL_VERSION);
        params.put("capabilities", Map.of());
        params.put("clientInfo", Map.of("name", "wechatBot2", "version", "1.0"));
        request("initialize", params, startupTimeout);
        notifyServer("notifications/initialized", Map.of());
    }

    private synchronized JsonNode request(
            String method, Map<String, Object> params, Duration requestTimeout) {
        long id = requestIds.incrementAndGet();
        write(Map.of("jsonrpc", "2.0", "id", id, "method", method, "params", params));
        JsonNode response = readResponse(id, requestTimeout);
        JsonNode error = response.path("error");
        if (!error.isMissingNode()) {
            throw new IllegalStateException("Chrome DevTools MCP 错误 "
                    + error.path("code").asInt() + "：" + error.path("message").asText());
        }
        JsonNode result = response.path("result");
        if (result.isMissingNode()) {
            throw new IllegalStateException("Chrome DevTools MCP 响应缺少 result");
        }
        return result;
    }

    private void notifyServer(String method, Map<String, Object> params) {
        write(Map.of("jsonrpc", "2.0", "method", method, "params", params));
    }

    private void write(Map<String, Object> message) {
        try {
            writer.write(objectMapper.writeValueAsString(message));
            writer.newLine();
            writer.flush();
        } catch (IOException exception) {
            close();
            throw new IllegalStateException("Chrome DevTools MCP 连接已中断", exception);
        }
    }

    private JsonNode readResponse(long expectedId, Duration requestTimeout) {
        FutureTask<JsonNode> task = new FutureTask<>(() -> readMatchingResponse(expectedId));
        Thread.ofVirtual().name("browser-mcp-response").start(task);
        try {
            return task.get(requestTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException exception) {
            close();
            throw new IllegalStateException("Chrome DevTools MCP 响应超时", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            close();
            throw new IllegalStateException("Chrome DevTools MCP 调用被中断", exception);
        } catch (ExecutionException exception) {
            close();
            throw new IllegalStateException("读取 Chrome DevTools MCP 响应失败", exception.getCause());
        }
    }

    private JsonNode readMatchingResponse(long expectedId) throws IOException {
        String line;
        while ((line = reader.readLine()) != null) {
            JsonNode message = objectMapper.readTree(line);
            if (message.path("id").asLong(Long.MIN_VALUE) == expectedId) {
                return message;
            }
        }
        throw new IOException("Chrome DevTools MCP 进程已退出，退出码 " + exitCode());
    }

    private int exitCode() {
        try {
            return process.exitValue();
        } catch (IllegalThreadStateException ignored) {
            return -1;
        }
    }

    private static String contentText(JsonNode result, String fallback) {
        StringBuilder text = new StringBuilder();
        for (JsonNode content : result.path("content")) {
            if ("text".equals(content.path("type").asText()) && !content.path("text").asText().isBlank()) {
                if (!text.isEmpty()) text.append('\n');
                text.append(content.path("text").asText());
            }
        }
        return text.isEmpty() ? fallback : text.toString();
    }

    private static String platformCommand(String command) {
        if (System.getProperty("os.name", "").toLowerCase().contains("win")
                && "npx".equalsIgnoreCase(command)) {
            return "npx.cmd";
        }
        return command;
    }

    static java.util.List<String> processCommand(BrowserProperties properties) {
        java.util.List<String> command = new ArrayList<>();
        command.add(platformCommand(properties.getCommand()));
        command.add("-y");
        command.add(properties.getPackageName());
        command.add("--headless=" + properties.isHeadless());
        command.add("--isolated=" + properties.isIsolated());
        command.add("--no-usage-statistics");
        command.add("--no-performance-crux");
        for (String hostPattern : BLOCKED_HOST_PATTERNS) {
            command.add("--blocked-url-pattern=http://" + hostPattern + "/*");
            command.add("--blocked-url-pattern=https://" + hostPattern + "/*");
        }
        return command;
    }

    private static void validate(BrowserProperties properties) {
        if (!properties.isEnabled()) {
            throw new IllegalStateException("浏览器工具当前未启用");
        }
        if (properties.getCommand() == null || properties.getCommand().isBlank()
                || properties.getPackageName() == null || properties.getPackageName().isBlank()) {
            throw new IllegalStateException("Chrome DevTools MCP 启动命令配置不完整");
        }
        Duration timeout = properties.getActionTimeout();
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            throw new IllegalStateException("Chrome DevTools MCP 操作超时必须大于 0");
        }
        Duration startupTimeout = properties.getStartupTimeout();
        if (startupTimeout == null || startupTimeout.isZero() || startupTimeout.isNegative()) {
            throw new IllegalStateException("Chrome DevTools MCP 启动超时必须大于 0");
        }
    }

    @Override
    public void close() {
        try {
            writer.close();
        } catch (IOException ignored) {
            // 进程关闭仍会继续执行。
        }
        process.destroy();
        try {
            if (!process.waitFor(2, TimeUnit.SECONDS)) {
                process.destroyForcibly();
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
        }
    }
}

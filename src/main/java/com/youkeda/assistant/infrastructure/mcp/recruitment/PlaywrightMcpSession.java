package com.youkeda.assistant.infrastructure.mcp.recruitment;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import jakarta.annotation.PreDestroy;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Collectors;

/** 官方 Playwright MCP 的惰性、单进程 stdio 会话。 */
@Component
@ConditionalOnProperty(name = "agent.recruitment.liepin.enabled", havingValue = "true")
final class PlaywrightMcpSession {

    private final PlaywrightMcpProperties properties;
    private McpSyncClient client;

    PlaywrightMcpSession(PlaywrightMcpProperties properties) {
        this.properties = properties;
    }

    synchronized String call(String toolName, Map<String, Object> arguments) {
        CallToolResult result = client().callTool(new CallToolRequest(toolName, arguments));
        String text = result.content().stream()
                .filter(TextContent.class::isInstance)
                .map(TextContent.class::cast)
                .map(TextContent::text)
                .collect(Collectors.joining("\n"));
        if (Boolean.TRUE.equals(result.isError())) {
            throw new IllegalStateException("Playwright MCP 工具调用失败：" + text);
        }
        return truncate(text);
    }

    private McpSyncClient client() {
        if (client != null && client.isInitialized()) return client;
        validateProperties();
        Path npmCache = createDirectory(properties.getNpmCache());
        Path runtimeDirectory = createDirectory(properties.getRuntimeDirectory());
        Path browserDirectory = createDirectory(runtimeDirectory.resolve("browsers").toString());
        ServerParameters parameters = ServerParameters.builder(properties.getCommand())
                .args("/d", "/s", "/c", properties.getNpxCommand(), "-y",
                        properties.getPackageSpec(), "--browser", properties.getBrowser(),
                        "--headless", "--isolated", "--image-responses", "omit",
                        "--output-mode", "stdout", "--snapshot-mode", "full")
                .addEnvVar("NPM_CONFIG_CACHE", npmCache.toString())
                .addEnvVar("TEMP", runtimeDirectory.toString())
                .addEnvVar("TMP", runtimeDirectory.toString())
                .addEnvVar("LOCALAPPDATA", runtimeDirectory.toString())
                .addEnvVar("PLAYWRIGHT_BROWSERS_PATH", browserDirectory.toString())
                .build();
        StdioClientTransport transport = new StdioClientTransport(
                parameters, McpJsonDefaults.getMapper());
        client = McpClient.sync(transport)
                .requestTimeout(properties.getTimeout())
                .initializationTimeout(properties.getTimeout())
                .build();
        client.initialize();
        return client;
    }

    private String truncate(String text) {
        int max = properties.getMaxResponseChars();
        if (text == null || text.length() <= max) return text == null ? "" : text;
        return text.substring(0, max) + "\n[内容已按安全上限截断]";
    }

    private void validateProperties() {
        if (properties.getCommand() == null || properties.getCommand().isBlank()
                || properties.getNpxCommand() == null || properties.getNpxCommand().isBlank()
                || properties.getPackageSpec() == null || properties.getPackageSpec().isBlank()
                || properties.getNpmCache() == null || properties.getNpmCache().isBlank()
                || properties.getRuntimeDirectory() == null
                || properties.getRuntimeDirectory().isBlank()) {
            throw new IllegalStateException("Playwright MCP 命令配置不完整");
        }
        if (properties.getTimeout() == null || properties.getTimeout().isZero()
                || properties.getTimeout().isNegative()) {
            throw new IllegalStateException("Playwright MCP timeout 必须大于 0");
        }
        if (properties.getMaxResponseChars() < 1_000) {
            throw new IllegalStateException("Playwright MCP max-response-chars 不能小于 1000");
        }
    }

    private static Path createDirectory(String configuredPath) {
        Path path = Path.of(configuredPath).toAbsolutePath().normalize();
        try {
            return Files.createDirectories(path);
        } catch (IOException error) {
            throw new IllegalStateException("无法创建 Playwright MCP 运行目录：" + path, error);
        }
    }

    @PreDestroy
    synchronized void close() {
        if (client != null) {
            client.closeGracefully();
            client = null;
        }
    }
}

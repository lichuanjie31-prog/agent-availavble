package com.youkeda.assistant.infrastructure.mcp.notion.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import com.youkeda.assistant.infrastructure.mcp.notion.NotionMcpProperties;
import org.junit.jupiter.api.Test;

import javax.net.ssl.SSLHandshakeException;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NotionMcpClientTest {
    @Test
    void reportsDeepestInitializationFailure() {
        RuntimeException failure = new RuntimeException("outer",
                new IllegalStateException("middle", new IllegalArgumentException("HTTP 400")));

        assertEquals("IllegalArgumentException: HTTP 400",
                NotionMcpClient.rootMessage(failure));
    }

    @Test
    void retriesOnlyTransientNetworkFailures() {
        assertTrue(NotionMcpClient.isTransientNetworkFailure(
                new RuntimeException(new SSLHandshakeException("reset"))));
        assertTrue(NotionMcpClient.isTransientNetworkFailure(
                new RuntimeException(new SocketException("reset"))));
        assertFalse(NotionMcpClient.isTransientNetworkFailure(
                new IllegalStateException("HTTP 401")));
    }

    @Test
    void completesMcpHandshakeAndToolCallsOverHttp() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        AtomicReference<Throwable> handlerFailure = new AtomicReference<>();
        server.createContext("/mcp", exchange -> {
            try {
                String request = new String(exchange.getRequestBody().readAllBytes(),
                        StandardCharsets.UTF_8);
                assertEquals("Bearer test-token",
                        exchange.getRequestHeaders().getFirst("Authorization"));
                String response;
                int status = 200;
                if (request.contains("\"method\":\"initialize\"")) {
                    assertNull(exchange.getRequestHeaders().getFirst("MCP-Protocol-Version"));
                    exchange.getResponseHeaders().add("Mcp-Session-Id", "session-1");
                    response = "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{"
                            + "\"protocolVersion\":\"2025-06-18\",\"capabilities\":{},"
                            + "\"serverInfo\":{\"name\":\"test\",\"version\":\"1\"}}}";
                } else if (request.contains("notifications/initialized")) {
                    assertEquals("session-1",
                            exchange.getRequestHeaders().getFirst("Mcp-Session-Id"));
                    response = "";
                    status = 202;
                } else if (request.contains("tools/list")) {
                    response = "{\"jsonrpc\":\"2.0\",\"id\":2,\"result\":{"
                            + "\"tools\":[{\"name\":\"notion-create-pages\"}]}}";
                } else {
                    response = "{\"jsonrpc\":\"2.0\",\"id\":3,\"result\":{"
                            + "\"content\":[{\"type\":\"text\",\"text\":\"created\"}]}}";
                }
                byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
            } catch (Throwable failure) {
                handlerFailure.set(failure);
                exchange.sendResponseHeaders(500, -1);
            } finally {
                exchange.close();
            }
        });
        server.start();
        try {
            NotionMcpProperties properties = new NotionMcpProperties();
            properties.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
            properties.setEndpoint("/mcp");
            properties.setTimeout(Duration.ofSeconds(5));
            properties.setConnectionAttempts(1);
            NotionMcpClient client = new NotionMcpClient(properties, new ObjectMapper());

            try (NotionMcpClient.Session session = client.connect("test-token")) {
                assertEquals(java.util.Set.of("notion-create-pages"), session.tools());
                assertEquals("created", session.call("notion-create-pages", Map.of()));
            }
            assertNull(handlerFailure.get());
        } finally {
            server.stop(0);
        }
    }
}

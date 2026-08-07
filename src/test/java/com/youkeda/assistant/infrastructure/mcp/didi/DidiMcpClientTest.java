package com.youkeda.assistant.infrastructure.mcp.didi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DidiMcpClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) server.stop(0);
    }

    @Test
    void sendsToolCallAndPreservesStringCoordinates() throws Exception {
        AtomicReference<String> requestBody = new AtomicReference<>();
        AtomicReference<String> query = new AtomicReference<>();
        startServer(exchange -> {
            requestBody.set(readBody(exchange));
            query.set(exchange.getRequestURI().getRawQuery());
            respond(exchange, 200, """
                    {"jsonrpc":"2.0","id":1,"result":{
                      "content":[{"type":"text","text":"预估成功"}],
                      "structuredContent":{"traceId":"trace-1"}}}
                    """);
        });

        DidiMcpClient client = client("secret-key");
        String result = client.estimateRide(
                "116.321", "39.895", "北京西站",
                "116.306", "40.052", "西二旗");

        assertTrue(result.contains("trace-1"));
        assertEquals("key=secret-key", query.get());
        JsonNode request = objectMapper.readTree(requestBody.get());
        assertEquals("tools/call", request.path("method").asText());
        assertEquals("taxi_estimate", request.path("params").path("name").asText());
        JsonNode arguments = request.path("params").path("arguments");
        assertTrue(arguments.path("from_lng").isTextual());
        assertEquals("116.321", arguments.path("from_lng").asText());
        assertEquals("39.895", arguments.path("from_lat").asText());
    }

    @Test
    void convertsJsonRpcErrorToSafeException() throws Exception {
        startServer(exchange -> respond(exchange, 200, """
                {"jsonrpc":"2.0","id":1,
                 "error":{"code":-32002,"message":"authentication failed"}}
                """));

        RuntimeException error = assertThrows(RuntimeException.class,
                () -> client("invalid-key").searchPlace("北京西站", "北京市", null));

        assertTrue(error.getMessage().contains("-32002"));
        assertTrue(error.getMessage().contains("authentication failed"));
        assertTrue(!error.getMessage().contains("invalid-key"));
    }

    @Test
    void acceptsStreamableHttpEventResponse() throws Exception {
        startServer(exchange -> {
            byte[] bytes = """
                    event: message
                    data: {"jsonrpc":"2.0","id":1,"result":{"content":[{"type":"text","text":"places"}]}}

                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });

        assertEquals("places", client("secret-key")
                .searchPlace("北京西站", "北京市", null));
    }

    @Test
    void allowsStartupWithoutKeyAndReportsConfigurationOnFirstCall() {
        DidiMcpProperties properties = new DidiMcpProperties();
        properties.setKey("");
        DidiMcpClient client = new DidiMcpClient(
                properties, objectMapper, RestClient.builder());

        RuntimeException error = assertThrows(RuntimeException.class,
                () -> client.searchPlace("北京西站", "北京市", null));

        assertTrue(error.getMessage().contains("DIDI_MCP_KEY 未配置"));
    }

    private DidiMcpClient client(String key) {
        DidiMcpProperties properties = new DidiMcpProperties();
        properties.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
        properties.setEndpoint("/mcp");
        properties.setKey(key);
        properties.setTimeout(Duration.ofSeconds(2));
        return new DidiMcpClient(properties, objectMapper, RestClient.builder());
    }

    private void startServer(ExchangeHandler handler) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/mcp", exchange -> handler.handle(exchange));
        server.start();
    }

    private static String readBody(HttpExchange exchange) throws IOException {
        return new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }

    private static void respond(HttpExchange exchange, int status, String body)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    @FunctionalInterface
    private interface ExchangeHandler {
        void handle(HttpExchange exchange) throws IOException;
    }
}

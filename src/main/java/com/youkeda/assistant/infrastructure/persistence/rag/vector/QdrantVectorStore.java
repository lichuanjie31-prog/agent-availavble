package com.youkeda.assistant.infrastructure.persistence.rag.vector;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.youkeda.assistant.infrastructure.persistence.rag.config.RagProperties;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * 基于 Qdrant REST API 的向量存储实现。
 *
 * <p>首次读写时按配置维度懒创建 Collection。所有向量都携带账号、知识库、
 * 文档和切片序号等载荷，检索与删除操作通过载荷过滤实现数据隔离。</p>
 */
@Component
public class QdrantVectorStore implements VectorStore {
    private final RagProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    /** 避免每次请求都重复检查 Collection，volatile 保证线程间可见性。 */
    private volatile boolean collectionReady;

    public QdrantVectorStore(RagProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    @Override
    public void upsert(List<VectorChunk> chunks) {
        if (chunks.isEmpty()) return;
        ensureCollection();
        ObjectNode body = objectMapper.createObjectNode();
        ArrayNode points = body.putArray("points");
        for (VectorChunk chunk : chunks) {
            ObjectNode point = points.addObject();
            point.put("id", chunk.id());
            ArrayNode vector = point.putArray("vector");
            chunk.vector().forEach(vector::add);
            ObjectNode payload = point.putObject("payload");
            payload.put("accountId", chunk.accountId());
            payload.put("knowledgeBaseId", chunk.knowledgeBaseId());
            payload.put("documentId", chunk.documentId());
            payload.put("fileName", chunk.fileName());
            payload.put("chunkIndex", chunk.chunkIndex());
            payload.put("content", chunk.content());
        }
        send("PUT", collectionPath("/points?wait=true"), body);
    }

    @Override
    public List<RetrievedChunk> search(String accountId, String knowledgeBaseId,
                                       List<Double> queryVector, int limit) {
        return search(accountId, knowledgeBaseId, null, queryVector, limit);
    }

    @Override
    public List<RetrievedChunk> search(String accountId, String knowledgeBaseId,
                                       String documentId, List<Double> queryVector, int limit) {
        ensureCollection();
        ObjectNode body = objectMapper.createObjectNode();
        ArrayNode query = body.putArray("query");
        queryVector.forEach(query::add);
        body.put("limit", Math.max(1, Math.min(limit, 20)));
        body.put("with_payload", true);
        ArrayNode must = body.putObject("filter").putArray("must");
        addMatch(must, "accountId", accountId);
        if (knowledgeBaseId != null && !knowledgeBaseId.isBlank()) {
            addMatch(must, "knowledgeBaseId", knowledgeBaseId);
        }
        if (documentId != null && !documentId.isBlank()) {
            addMatch(must, "documentId", documentId);
        }
        JsonNode response = send("POST", collectionPath("/points/query"), body);
        JsonNode points = response.path("result").path("points");
        List<RetrievedChunk> result = new ArrayList<>();
        if (points.isArray()) {
            for (JsonNode point : points) {
                JsonNode payload = point.path("payload");
                result.add(new RetrievedChunk(
                        payload.path("knowledgeBaseId").asText(),
                        payload.path("documentId").asText(),
                        payload.path("fileName").asText(),
                        payload.path("chunkIndex").asInt(),
                        payload.path("content").asText(),
                        point.path("score").asDouble()));
            }
        }
        return List.copyOf(result);
    }

    @Override
    public void deleteDocument(String documentId) {
        deleteBy("documentId", documentId);
    }

    @Override
    public void deleteKnowledgeBase(String knowledgeBaseId) {
        deleteBy("knowledgeBaseId", knowledgeBaseId);
    }

    private void deleteBy(String key, String value) {
        ensureCollection();
        ObjectNode body = objectMapper.createObjectNode();
        ArrayNode must = body.putObject("filter").putArray("must");
        addMatch(must, key, value);
        send("POST", collectionPath("/points/delete?wait=true"), body);
    }

    private void addMatch(ArrayNode must, String key, String value) {
        ObjectNode condition = must.addObject();
        condition.put("key", key);
        condition.putObject("match").put("value", value);
    }

    /** 以线程安全方式确认 Collection 存在，并在缺失时创建。 */
    private synchronized void ensureCollection() {
        if (collectionReady) return;
        properties.requireEnabled();
        HttpResponse<String> current = raw("GET", collectionPath(""), null);
        if (current.statusCode() == 404) {
            ObjectNode body = objectMapper.createObjectNode();
            ObjectNode vectors = body.putObject("vectors");
            vectors.put("size", properties.getEmbeddingDimensions());
            vectors.put("distance", "Cosine");
            send("PUT", collectionPath(""), body);
        } else if (current.statusCode() / 100 != 2) {
            throw new IllegalStateException("Qdrant 连接失败，HTTP " + current.statusCode());
        }
        collectionReady = true;
    }

    private String collectionPath(String suffix) {
        return "/collections/" + properties.getCollection() + suffix;
    }

    /** 发送 Qdrant 请求，统一处理非成功状态和 JSON 反序列化。 */
    private JsonNode send(String method, String path, JsonNode body) {
        try {
            HttpResponse<String> response = raw(method, path, body);
            if (response.statusCode() / 100 != 2) {
                throw new IllegalStateException("Qdrant 请求失败，HTTP " + response.statusCode());
            }
            return response.body() == null || response.body().isBlank()
                    ? objectMapper.createObjectNode() : objectMapper.readTree(response.body());
        } catch (Exception e) {
            if (e instanceof IllegalStateException stateException) throw stateException;
            throw new IllegalStateException("Qdrant 请求失败: " + e.getMessage(), e);
        }
    }

    /** 构造底层 HTTP 请求并附加可选的 Qdrant API Key。 */
    private HttpResponse<String> raw(String method, String path, JsonNode body) {
        try {
            String baseUrl = properties.getQdrantUrl().replaceAll("/+$", "");
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                    .timeout(Duration.ofSeconds(30))
                    .header("Content-Type", "application/json");
            if (properties.getQdrantApiKey() != null && !properties.getQdrantApiKey().isBlank()) {
                builder.header("api-key", properties.getQdrantApiKey());
            }
            builder.method(method, body == null
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(body.toString()));
            return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Qdrant 请求被中断", e);
        } catch (Exception e) {
            throw new IllegalStateException("Qdrant 连接失败: " + e.getMessage(), e);
        }
    }
}

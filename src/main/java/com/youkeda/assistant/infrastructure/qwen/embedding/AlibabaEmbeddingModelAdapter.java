package com.youkeda.assistant.infrastructure.qwen.embedding;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.youkeda.assistant.infrastructure.persistence.rag.config.RagProperties;
import com.youkeda.assistant.platform.model.EmbeddingModelPort;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 阿里 {@code text-embedding-v4} 的 OpenAI 兼容客户端。
 *
 * <p>模型每次最多接受十段文本，因此较大的文档会分批请求。网络请求使用
 * OkHttp，并在瞬时连接故障时进行有限次数重试。</p>
 */
@Component
public class AlibabaEmbeddingModelAdapter implements EmbeddingModelPort {
    private static final int MAX_BATCH_SIZE = 10;
    private static final int MAX_ATTEMPTS = 3;
    private static final long RETRY_DELAY_MILLIS = 500L;
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private final RagProperties properties;
    private final ObjectMapper objectMapper;
    private final OkHttpClient httpClient;

    public AlibabaEmbeddingModelAdapter(RagProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = new OkHttpClient.Builder()
                .protocols(List.of(Protocol.HTTP_1_1))
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build();
    }

    /** 按模型批量上限拆分输入，并保持向量结果与原文本顺序一致。 */
    @Override
    public List<List<Double>> embedDocuments(List<String> texts) {
        properties.requireEnabled();
        List<List<Double>> vectors = new ArrayList<>(texts.size());
        for (int start = 0; start < texts.size(); start += MAX_BATCH_SIZE) {
            int end = Math.min(texts.size(), start + MAX_BATCH_SIZE);
            vectors.addAll(request(texts.subList(start, end)));
        }
        return List.copyOf(vectors);
    }

    /** 为用户问题生成单个检索向量。 */
    @Override
    public List<Double> embedQuery(String text) {
        return embedDocuments(List.of(text)).getFirst();
    }

    /** 调用一次向量接口并校验返回数量和向量维度。 */
    private List<List<Double>> request(List<String> texts) {
        try {
            ObjectNode body = objectMapper.createObjectNode();
            body.put("model", properties.getEmbeddingModel());
            body.put("dimensions", properties.getEmbeddingDimensions());
            ArrayNode input = body.putArray("input");
            texts.forEach(input::add);

            String baseUrl = properties.getEmbeddingBaseUrl().replaceAll("/+$", "");
            Request request = new Request.Builder()
                    .url(baseUrl + "/embeddings")
                    .header("Authorization", "Bearer " + properties.getEmbeddingApiKey())
                    .post(RequestBody.create(body.toString(), JSON))
                    .build();
            HttpResult response = sendWithRetry(request);
            if (response.statusCode() / 100 != 2) {
                throw new IllegalStateException("阿里向量模型调用失败，HTTP "
                        + response.statusCode() + ": " + response.body());
            }
            JsonNode data = objectMapper.readTree(response.body()).path("data");
            if (!data.isArray() || data.size() != texts.size()) {
                throw new IllegalStateException("阿里向量模型返回数量异常");
            }
            List<List<Double>> vectors = new ArrayList<>(data.size());
            for (JsonNode item : data) {
                List<Double> vector = new ArrayList<>();
                item.path("embedding").forEach(value -> vector.add(value.asDouble()));
                if (vector.size() != properties.getEmbeddingDimensions()) {
                    throw new IllegalStateException("向量维度异常: " + vector.size());
                }
                vectors.add(List.copyOf(vector));
            }
            return vectors;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("阿里向量模型调用被中断", e);
        } catch (Exception e) {
            if (e instanceof IllegalStateException stateException) throw stateException;
            throw new IllegalStateException("阿里向量模型调用失败: " + e.getMessage(), e);
        }
    }

    /** 仅针对连接层异常重试，业务错误响应交给调用方处理。 */
    private HttpResult sendWithRetry(Request request) throws IOException, InterruptedException {
        IOException lastException = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try (Response response = httpClient.newCall(request).execute()) {
                String body = response.body() == null ? "" : response.body().string();
                return new HttpResult(response.code(), body);
            } catch (IOException exception) {
                lastException = exception;
                if (attempt == MAX_ATTEMPTS) throw exception;
                Thread.sleep(RETRY_DELAY_MILLIS * attempt);
            }
        }
        throw lastException;
    }

    private record HttpResult(int statusCode, String body) { }
}

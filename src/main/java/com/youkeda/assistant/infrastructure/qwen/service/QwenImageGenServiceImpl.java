package com.youkeda.assistant.infrastructure.qwen.service;

import com.youkeda.assistant.bootstrap.config.QwenImageProperties;
import com.youkeda.assistant.infrastructure.qwen.service.ImageGenService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.util.Map;

@Service
public class QwenImageGenServiceImpl implements ImageGenService {

    private static final Logger log = LoggerFactory.getLogger(QwenImageGenServiceImpl.class);

    private static final String SUBMIT_PATH = "/api/v1/services/aigc/text2image/image-synthesis";
    private static final String TASK_PATH = "/api/v1/tasks/";

    private final RestClient restClient;
    private final QwenImageProperties properties;

    public QwenImageGenServiceImpl(@Qualifier("qwenImageRestClient") RestClient qwenImageRestClient,
                                   QwenImageProperties properties) {
        this.restClient = qwenImageRestClient;
        this.properties = properties;
        String apiKey = properties.getApiKey();
        log.info("千问图片 API配置：baseUrl={}, apiKey={}...{}",
                properties.getBaseUrl(),
                apiKey != null && apiKey.length() > 4 ? apiKey.substring(0, 4) : "null",
                apiKey != null && apiKey.length() > 4 ? apiKey.substring(apiKey.length() - 4) : "");
    }

    @Override
    public byte[] generate(String prompt) {
        // 1. 提交生成任务
        String taskId = submitTask(prompt);
        log.info("图片生成任务已提交：taskId={}", taskId);

        // 2. 轮询等待完成
        String imageUrl = waitForResult(taskId);
        log.info("图片生成完成：url={}", imageUrl);

        // 3. 下载图片
        return downloadImage(imageUrl);
    }

    private String submitTask(String prompt) {
        Map<String, Object> body = Map.of(
                "model", properties.getModel(),
                "input", Map.of("prompt", prompt),
                "parameters", Map.of(
                        "n", properties.getN(),
                        "size", properties.getSize()
                )
        );

        Map<String, Object> response = restClient.post()
                .uri(SUBMIT_PATH)
                .header("X-DashScope-Async", "enable")
                .body(body)
                .retrieve()
                .body(Map.class);

        Map<String, Object> output = (Map<String, Object>) response.get("output");
        return (String) output.get("task_id");
    }

    private String waitForResult(String taskId) {
        int maxRetries = 60; // 最多等 60 次，每次 2 秒
        for (int i = 0; i < maxRetries; i++) {
            try {
                Thread.sleep(2000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("等待图片生成被中断", e);
            }

            Map<String, Object> response = restClient.get()
                    .uri(TASK_PATH + taskId)
                    .retrieve()
                    .body(Map.class);

            Map<String, Object> output = (Map<String, Object>) response.get("output");
            String status = (String) output.get("task_status");

            log.info("任务状态：taskId={}, status={}", taskId, status);

            if ("SUCCEEDED".equals(status)) {
                java.util.List<Map<String, Object>> results =
                        (java.util.List<Map<String, Object>>) output.get("results");
                log.info("结果：{}", results);
                Map<String, Object> firstResult = results.get(0);
                return (String) firstResult.get("url");
            } else if ("FAILED".equals(status)) {
                throw new RuntimeException("图片生成失败：" + output.get("message"));
            }
        }
        throw new RuntimeException("图片生成超时");
    }

    private byte[] downloadImage(String imageUrl) {
        // 用新的 RestClient 下载，不带 Authorization header
        return RestClient.builder()
                .build()
                .get()
                .uri(URI.create(imageUrl))
                .retrieve()
                .body(byte[].class);
    }
}

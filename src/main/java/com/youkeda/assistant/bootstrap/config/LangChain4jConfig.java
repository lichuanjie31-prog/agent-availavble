package com.youkeda.assistant.bootstrap.config;

import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import java.time.Duration;

@Configuration
public class LangChain4jConfig {

    /** 创建连接千问 OpenAI 兼容接口的 LangChain4j 模型客户端。 */
    @Bean
    @Primary
    public ChatLanguageModel chatLanguageModel(QwenProperties properties) {
        // 关闭 langchain4j 内置重试（maxRetries=1 表示仅尝试 1 次，不重试），
        // 由 LlmCallNode 实现指数退避重试，避免双重重试叠加。
        return OpenAiChatModel.builder()
                .baseUrl(properties.getBaseUrl())
                .apiKey(properties.getApiKey())
                .modelName(properties.getModel())
                .temperature(0.7)
                .timeout(Duration.ofSeconds(120))
                .maxRetries(1)
                .build();
    }

    @Bean("visionChatLanguageModel")
    public ChatLanguageModel visionChatLanguageModel(QwenProperties properties) {
        return OpenAiChatModel.builder()
                .baseUrl(properties.getBaseUrl())
                .apiKey(properties.getApiKey())
                .modelName(properties.getVisionModel())
                .temperature(0.2)
                .timeout(Duration.ofSeconds(120))
                .maxRetries(1)
                .build();
    }
}

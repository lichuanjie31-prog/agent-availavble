package com.youkeda.assistant.bootstrap.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/** 千问 TTS 和 ASR HTTP 客户端配置。 */
@Configuration
public class QwenConfig {

    /** 创建携带工作空间认证信息的千问 REST 客户端。 */
    @Bean
    @Qualifier("qwenRestClient")
    public RestClient qwenRestClient(QwenProperties properties) {
        return RestClient.builder()
                .baseUrl(properties.getBaseUrl())
                .defaultHeader("Authorization", "Bearer " + properties.getApiKey())
                .defaultHeader("Content-Type", "application/json")
                .build();
    }
}

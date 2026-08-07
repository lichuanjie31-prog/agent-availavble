package com.youkeda.assistant.bootstrap.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class QwenImageConfig {

    private static final Logger log = LoggerFactory.getLogger(QwenImageConfig.class);

    @Bean
    public RestClient qwenImageRestClient(QwenImageProperties properties) {
        String apiKey = properties.getApiKey();

        return RestClient.builder()
                .baseUrl(properties.getBaseUrl())
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .defaultHeader("Content-Type", "application/json")
                .build();
    }
}

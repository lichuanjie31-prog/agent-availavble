package com.youkeda.assistant.bootstrap.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "qwen.image")
public class QwenImageProperties {

    private String apiKey;
    private String baseUrl = "https://dashscope.aliyuncs.com";
    private String model = "wanx-v1";
    private String size = "1024*1024";
    private int n = 1;
}

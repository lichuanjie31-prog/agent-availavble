package com.youkeda.assistant.bootstrap.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 集中管理千问文本、语音合成和语音识别模型配置。 */
@Data
@Component
@ConfigurationProperties(prefix = "qwen")
public class QwenProperties {
    /** 阿里云百炼工作空间 API Key。 */
    private String apiKey;

    /** 千问 OpenAI 兼容接口的基础地址。 */
    private String baseUrl;

    /** Agent 使用的千问文本模型名称。 */
    private String model;

    /** 微信图片内容理解使用的视觉模型。 */
    private String visionModel = "qwen-vl-plus";

    /** 文字转语音模型名称。 */
    private String ttsModel = "qwen-audio-3.0-tts-flash";

    /** 文字转语音使用的音色。 */
    private String ttsVoice = "longanhuan_v3.6";

    /** 语音识别模型名称。 */
    private String asrModel = "qwen3-asr-flash";
}

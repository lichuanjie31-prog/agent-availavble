package com.youkeda.assistant.infrastructure.qwen.service;

import com.alibaba.dashscope.audio.ttsv2.SpeechSynthesisParam;
import com.alibaba.dashscope.audio.ttsv2.SpeechSynthesizer;
import com.alibaba.dashscope.utils.Constants;
import com.youkeda.assistant.bootstrap.config.QwenProperties;
import com.youkeda.assistant.infrastructure.qwen.service.QwenTtsService;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.nio.ByteBuffer;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 使用千问和 DashScope 接口实现语音合成与语音识别。 */
@Service
public class QwenTtsServiceImpl implements QwenTtsService {

    private static final Logger log = LoggerFactory.getLogger(QwenTtsServiceImpl.class);

    /** 官方限制为 Base64 编码后不超过 10 MB，此处按四分之三比例预留边界。 */
    private static final int MAX_ASR_SOURCE_BYTES = 7 * 1024 * 1024;

    private final RestClient restClient;
    private final QwenProperties properties;

    public QwenTtsServiceImpl(@Qualifier("qwenRestClient") RestClient restClient,
                              QwenProperties properties) {
        this.restClient = restClient;
        this.properties = properties;
    }

    /** 根据百炼工作空间地址配置 DashScope SDK 使用的 WebSocket 地址。 */
    @PostConstruct
    public void init() {
        String baseUrl = properties.getBaseUrl();
        if (baseUrl.contains("maas.aliyuncs.com")) {
            String host = baseUrl.replace("https://", "").replace("http://", "").split("/")[0];
            Constants.baseWebsocketApiUrl = "wss://" + host + "/api-ws/v1/inference";
            log.info("千问 DashScope WebSocket URL: {}", Constants.baseWebsocketApiUrl);
        }
    }

    /** 调用千问语音合成模型并返回完整 WAV 音频。 */
    @Override
    public byte[] synthesize(String text) {
        String ttsModel = properties.getTtsModel();
        String voice = properties.getTtsVoice();

        log.info("千问 TTS 转语音: {} 字", text.length());
        SpeechSynthesisParam param = SpeechSynthesisParam.builder()
                .apiKey(properties.getApiKey())
                .model(ttsModel)
                .voice(voice)
                .build();

        SpeechSynthesizer synthesizer = new SpeechSynthesizer(param, null);
        try {
            ByteBuffer audio = synthesizer.call(text);
            if (audio != null) {
                byte[] audioBytes = new byte[audio.remaining()];
                audio.get(audioBytes);
                log.debug("千问 TTS 完成: {} bytes", audioBytes.length);
                return audioBytes;
            }
            throw new IllegalStateException("千问 TTS 返回空音频");
        } catch (Exception e) {
            log.error("千问 TTS 调用失败", e);
            throw new IllegalStateException("千问 TTS 调用失败: " + e.getMessage(), e);
        } finally {
            try {
                synthesizer.getDuplexApi().close(1000, "bye");
            } catch (Exception ignored) {
                // 关闭连接失败不应覆盖主调用的结果或异常。
            }
        }
    }

    /** 将音频编码为 Data URL，并通过千问音频模型完成语音识别。 */
    @Override
    public String asr(byte[] audioBytes, String format) {
        if (audioBytes == null || audioBytes.length == 0) {
            throw new IllegalArgumentException("音频内容为空");
        }
        if (audioBytes.length > MAX_ASR_SOURCE_BYTES) {
            throw new IllegalArgumentException("音频文件过大，当前最大支持 7 MB");
        }
        String normalizedFormat = format == null ? "mp3" : format.toLowerCase();
        String mimeType = switch (normalizedFormat) {
            case "wav" -> "audio/wav";
            case "mp3" -> "audio/mpeg";
            case "m4a" -> "audio/mp4";
            case "aac" -> "audio/aac";
            default -> throw new IllegalArgumentException("不支持的音频格式: " + normalizedFormat);
        };
        String base64 = Base64.getEncoder().encodeToString(audioBytes);

        Map<String, Object> body = new HashMap<>();
        body.put("model", properties.getAsrModel());
        body.put("messages", List.of(Map.of(
                "role", "user",
                "content", List.of(Map.of(
                        "type", "input_audio",
                        "input_audio", Map.of("data", "data:" + mimeType + ";base64," + base64)
                ))
        )));
        // 直接调用 HTTP 时 asr_options 位于顶层，extra_body 是 OpenAI SDK 的透传写法。
        body.put("stream", false);
        body.put("asr_options", Map.of("language", "zh", "enable_itn", true));

        log.info("千问 ASR 语音识别: format={}", format);
        try {
            Map response = restClient.post()
                    .uri("/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);

            Map choice = ((List<Map>) response.get("choices")).getFirst();
            Map message = (Map) choice.get("message");
            String content = (String) message.get("content");
            if (content == null || content.isBlank()) {
                throw new IllegalStateException("千问 ASR 返回空识别结果");
            }
            return content.trim();
        } catch (Exception e) {
            log.error("千问 ASR 调用失败", e);
            throw new IllegalStateException("千问语音识别失败: " + e.getMessage(), e);
        }
    }
}

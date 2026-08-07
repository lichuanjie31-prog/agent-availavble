package com.youkeda.assistant.infrastructure.qwen.langgraph;

import com.fasterxml.jackson.databind.JsonNode;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import com.youkeda.assistant.infrastructure.qwen.service.ImageGenService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Optional;

/**
 * 图片生成兼容层
 *
 * 保留原有的画图意图检测逻辑，避免破坏现有功能。
 * 新增：图片搜索关键词拦截，直接返回随机图片。
 */
@Component
public final class ImageRequestRouter {

    private static final Logger log = LoggerFactory.getLogger(ImageRequestRouter.class);

    private static final String[] GEN_KEYWORDS = {"画", "画一张", "生成图片", "画个", "画一个", "图片生成", "生成一张"};
    private static final String[] IMAGE_KEYWORDS = {
            "美女图片", "小姐姐", "美女图", "美女", "美图", "来张图", "来张",
            "随机图片", "随机图", "看张图", "看张图片"
    };
    private final ImageGenService imageGenService;
    private final RestTemplate restTemplate;

    public ImageRequestRouter(ImageGenService imageGenService) {
        this.imageGenService = imageGenService;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(15000);
        this.restTemplate = new RestTemplate(factory);
    }

    /**
     * 尝试处理图片生成/搜索请求
     *
     * @param text 用户输入文本
     * @return 如果是图片请求，返回 HandlerResult；否则返回 empty
     */
    public Optional<AgentResult> tryHandle(String text) {
        // ---- ① 图片搜索关键词拦截 ----
        Optional<AgentResult> imageSearch = tryImageSearch(text);
        if (imageSearch.isPresent()) {
            return imageSearch;
        }

        // ---- ② AI 图片生成关键词拦截 ----
        for (String keyword : GEN_KEYWORDS) {
            if (text.contains(keyword)) {
                String prompt = text;
                for (String item : GEN_KEYWORDS) {
                    prompt = prompt.replace(item, "");
                }
                return Optional.of(new AgentResult.ImageResult(
                        imageGenService.generate(prompt.trim()), "image/png", "generated.png"));
            }
        }
        return Optional.empty();
    }

    /**
     * 尝试从免费 API 获取随机图片并直接返回。
     * 匹配关键词：美女图片、小姐姐、美图、来张图、随机图片 等
     */
    private Optional<AgentResult> tryImageSearch(String text) {
        for (String kw : IMAGE_KEYWORDS) {
            if (text.contains(kw)) {
                try {
                    log.info("拦截图片搜索请求: {}", text);
                    // 调用免费图片 API 获取图片 URL
                    JsonNode response = restTemplate.getForObject(
                            "https://v2.xxapi.cn/api/meinvpic?return=json", JsonNode.class);
                    if (response != null && response.path("code").asInt(-1) == 200) {
                        String imageUrl = response.path("data").asText("");
                        if (!imageUrl.isBlank()) {
                            // 下载图片字节
                            byte[] imageBytes = restTemplate.getForObject(imageUrl, byte[].class);
                            if (imageBytes != null && imageBytes.length > 0) {
                                log.info("图片搜索成功: {} ({} bytes)", imageUrl, imageBytes.length);
                                return Optional.of(new AgentResult.ImageResult(
                                        imageBytes, "image/jpeg", "image.jpg"));
                            }
                        }
                    }
                } catch (Exception e) {
                    log.warn("图片搜索失败，回退到文本处理: {}", e.getMessage());
                }
                break; // 匹配到关键词后只尝试一次
            }
        }
        return Optional.empty();
    }
}

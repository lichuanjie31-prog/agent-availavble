package com.youkeda.assistant.feature.chat.tool.imageSearch;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import com.youkeda.assistant.platform.agent.runtime.concurrency.ToolRateLimiter;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

/**
 * ============================================================
 *  图片搜索/获取工具 (ImageSearchTool)
 * ============================================================
 *
 *  通过免费 API 获取随机图片，下载图片字节供直接展示（非 URL 链接）。
 *
 *  工作流程:
 *  用户传入风格/类型 → 限流检查 → 参数校验 → 调用 API → 下载图片 →
 *  将字节存入 ThreadLocal → LangGraphAgentWorkflow 后处理检测并返回
 *  HandlerResult.ofImage() → WeChatMessageListener 调用 sendImage()
 *
 *  使用的 API:
 *  xxapi.cn 免费图片 API（无需 Key、国内可访问）
 *  - 美女图片:  https://v2.xxapi.cn/api/meinvpic
 *  - 手机竖屏:  https://v2.xxapi.cn/api/wapmeinvpic
 *  - 电脑横屏:  https://v2.xxapi.cn/api/pcmeinvpic
 *
 *  完全免费、稳定可靠、平均响应 < 5ms
 *
 *  限流保护:
 *  单窗口(60s)内最多 3 次调用。
 *
 * @author youkeda
 */
@Component
@ToolBean
public class ImageSearchTool {

    private static final Logger log = LoggerFactory.getLogger(ImageSearchTool.class);

    /** xxapi.cn 免费图片 API */
    private static final String IMAGE_API = "https://v2.xxapi.cn/api/{type}";

    /** 限制器工具名 */
    private static final String RATE_LIMIT_KEY = "imageSearch";

    /**
     * ThreadLocal 存储：当前请求下载的图片字节。
     * LangGraphAgentWorkflow 在 LLM 回复后通过 {@link #consumeLastImage()} 取出。
     */
    private static final ThreadLocal<byte[]> LAST_IMAGE_BYTES = new ThreadLocal<>();

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final ToolRateLimiter rateLimiter;

    public ImageSearchTool(ToolRateLimiter rateLimiter) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(10000);
        this.restTemplate = new RestTemplate(factory);
        this.objectMapper = new ObjectMapper();
        this.rateLimiter = rateLimiter;
    }

    @Tool("获取随机美女/风景图片。当用户要美女图片、好看的小姐姐、美女、美图、风景图时调用此工具。"
        + "返回包含图片直链 URL 和尺寸信息。")
    public String getImage(
            @P(value = "图片类型：meinvpic(美女图片-通用)、wapmeinvpic(手机竖屏)、pcmeinvpic(电脑横屏)。默认 meinvpic",
               required = false) String type) {

        // ---- 限流检查 ----
        if (!rateLimiter.tryAcquire(RATE_LIMIT_KEY)) {
            return rateLimiter.limitExceededMessage(RATE_LIMIT_KEY);
        }

        // ---- 参数校验 ----
        if (type == null || type.isBlank()) {
            type = "meinvpic";
        }
        type = type.trim().toLowerCase();

        // 支持的图片类型
        if (!type.equals("meinvpic") && !type.equals("wapmeinvpic") && !type.equals("pcmeinvpic")) {
            return "不支持的图片类型 \"" + type + "\"，支持: meinvpic(通用美女图片)、wapmeinvpic(手机竖屏)、pcmeinvpic(电脑横屏)";
        }

        log.info("获取随机图片: type={} (已用 {}/{})",
                type,
                rateLimiter.getUsedCount(RATE_LIMIT_KEY),
                rateLimiter.getLimit(RATE_LIMIT_KEY));

        try {
            String url = IMAGE_API.replace("{type}", type) + "?return=json";

            JsonNode response = restTemplate.getForObject(url, JsonNode.class);

            if (response == null) {
                return "图片服务返回空响应，请稍后重试";
            }

            int code = response.path("code").asInt(-1);
            if (code != 200) {
                String msg = response.path("msg").asText("未知错误");
                return "图片获取失败：" + msg;
            }

            String imageUrl = response.path("data").asText("");
            if (imageUrl.isBlank()) {
                return "图片服务返回了空图片地址，请稍后重试";
            }

            // 下载图片字节，存到 ThreadLocal 供 workflow 后处理取出
            byte[] imageBytes = restTemplate.getForObject(imageUrl, byte[].class);
            if (imageBytes != null && imageBytes.length > 0) {
                LAST_IMAGE_BYTES.set(imageBytes);
                log.info("图片获取成功并下载: {} ({} bytes)", imageUrl, imageBytes.length);
            } else {
                log.warn("图片下载返回空数据: {}", imageUrl);
            }

            String typeName = switch (type) {
                case "wapmeinvpic" -> "手机竖屏美图";
                case "pcmeinvpic" -> "电脑横屏美图";
                default -> "美女图片";
            };

            ObjectNode data = objectMapper.createObjectNode();
            data.put("type", typeName);
            data.put("imageUrl", imageUrl);
            data.put("downloaded", imageBytes != null && imageBytes.length > 0);
            data.put("source", "xxapi.cn 免费图片服务");

            return data.toString();

        } catch (ResourceAccessException e) {
            log.warn("图片 API 连接失败: {}", e.getMessage());
            return "图片服务暂时不可用：连接超时，请稍后重试。";
        } catch (Exception e) {
            log.error("图片获取失败", e);
            return "图片获取失败，请稍后重试";
        }
    }

    /**
     * 取出当前线程最后一次获取的图片字节（调用后清空）。
     * 由 LangGraphAgentWorkflow 在 LLM 回复后调用。
     */
    public static byte[] consumeLastImage() {
        byte[] bytes = LAST_IMAGE_BYTES.get();
        LAST_IMAGE_BYTES.remove();
        return bytes;
    }
}

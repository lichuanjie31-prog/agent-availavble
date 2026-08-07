package com.youkeda.assistant.feature.chat.tool.exchangeRate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import com.youkeda.assistant.platform.agent.runtime.concurrency.ToolRateLimiter;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.regex.Pattern;

/**
 * ============================================================
 *  汇率转换工具 (ExchangeRateTool)
 * ============================================================
 *
 *  通过外部免费 API 获取实时汇率并进行货币转换。
 *
 *  工作流程:
 *  用户传入参数 (from, to, amount) → 参数校验 → 调用 API → 计算并返回
 *
 *  使用的 API:
 *  https://api.exchangerate-api.com/v4/latest/{base}
 *  免费、无需 API Key，返回 JSON 格式的实时汇率数据。
 *
 * @author youkeda
 */
@Component
@ToolBean
public class ExchangeRateTool {

    private static final Logger log = LoggerFactory.getLogger(ExchangeRateTool.class);

    /** ISO 4217 货币代码正则：3个大写字母 */
    private static final Pattern CURRENCY_CODE = Pattern.compile("^[A-Z]{3}$");

    /** 免费汇率 API 地址 */
    private static final String API_URL = "https://api.exchangerate-api.com/v4/latest/{base}";

    private static final String RATE_LIMIT_KEY = "exchangeRate";

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final ToolRateLimiter rateLimiter;

    public ExchangeRateTool(ToolRateLimiter rateLimiter) {
        this.restTemplate = new RestTemplate();
        this.objectMapper = new ObjectMapper();
        this.rateLimiter = rateLimiter;
    }

    @Tool("根据实时汇率将一种货币转换为另一种货币。"
        + "当用户询问货币兑换、汇率查询、多少钱等于多少某种货币时调用此工具。"
        + "支持的货币代码为 ISO 4217 标准的三字母代码，例如: USD(美元)、CNY(人民币)、EUR(欧元)、JPY(日元)、GBP(英镑)。")
    public String getExchangeRate(
            @P("源货币代码，ISO 4217 标准的三字母代码，例如 USD、EUR、CNY") String from,
            @P("目标货币代码，ISO 4217 标准的三字母代码，例如 CNY、JPY、GBP") String to,
            @P(value = "需要转换的金额，默认为 1", required = false) Double amount) {

        // ---- 限流检查 ----
        if (!rateLimiter.tryAcquire(RATE_LIMIT_KEY)) {
            return rateLimiter.limitExceededMessage(RATE_LIMIT_KEY);
        }

        // ---- 参数校验 ----
        if (from == null || from.isBlank()) {
            return "错误：缺少源货币代码（from），例如 USD、CNY、EUR";
        }
        from = from.trim().toUpperCase();
        if (!CURRENCY_CODE.matcher(from).matches()) {
            return "错误：无效的源货币代码 \"" + from + "\"，必须为3个大写字母（ISO 4217 标准），例如 USD、CNY、EUR";
        }

        if (to == null || to.isBlank()) {
            return "错误：缺少目标货币代码（to），例如 CNY、JPY、GBP";
        }
        to = to.trim().toUpperCase();
        if (!CURRENCY_CODE.matcher(to).matches()) {
            return "错误：无效的目标货币代码 \"" + to + "\"，必须为3个大写字母（ISO 4217 标准），例如 CNY、JPY、GBP";
        }

        double amountValue = (amount != null) ? amount : 1.0;
        if (amountValue <= 0) {
            return "错误：金额必须大于 0";
        }

        // ---- 调用 API ----
        try {
            log.info("正在获取汇率: {} -> {}", from, to);

            JsonNode response = restTemplate.getForObject(API_URL, JsonNode.class, from);

            if (response == null) {
                return "汇率服务返回空响应，请稍后重试";
            }

            JsonNode rates = response.get("rates");
            if (rates == null || !rates.isObject()) {
                return "汇率服务返回的数据格式异常，请稍后重试";
            }

            JsonNode rateNode = rates.get(to);
            if (rateNode == null) {
                return "未找到目标货币 " + to + " 的汇率，请检查货币代码是否正确";
            }

            double rate = rateNode.asDouble();
            double convertedAmount = amountValue * rate;

            ObjectNode data = objectMapper.createObjectNode();
            data.put("from", from);
            data.put("to", to);
            data.put("amount", amountValue);
            data.put("rate", rate);
            data.put("convertedAmount", Math.round(convertedAmount * 100.0) / 100.0);

            log.info("汇率查询成功: {} {} = {} {}", amountValue, from, convertedAmount, to);
            return data.toString();

        } catch (Exception e) {
            log.error("调用汇率 API 失败", e);
            return "获取汇率失败，请稍后重试: " + e.getMessage();
        }
    }
}

package com.youkeda.assistant.feature.chat.tool.weather;

import com.fasterxml.jackson.databind.JsonNode;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import com.youkeda.assistant.platform.agent.runtime.concurrency.ToolRateLimiter;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Optional;

/**
 * 天气查询工具（LangChain4j @Tool 方式）
 */
@Component
@ToolBean
public final class WeatherTool {

    private static final Logger log = LoggerFactory.getLogger(WeatherTool.class);

    private static final String RATE_LIMIT_KEY = "weather";

    private final OpenMeteoClient openMeteoClient;
    private final ToolRateLimiter rateLimiter;

    public WeatherTool(OpenMeteoClient openMeteoClient, ToolRateLimiter rateLimiter) {
        this.openMeteoClient = openMeteoClient;
        this.rateLimiter = rateLimiter;
    }

    @Tool("查询指定城市的天气信息，包括天气状况、温度、体感温度、湿度和风速。"
        + "支持三种查询模式："
        + "1. 当前天气：不传 date 参数或传今天日期"
        + "2. 历史天气：传过去日期（如昨天、上周、2024-01-15）"
        + "3. 未来预报：传未来日期（如明天、下周、2026-08-01）"
        + "当用户询问某个城市任意时间的天气时都应调用此工具，"
        + "根据用户描述的时间自动计算 date 参数。")
    public String getWeather(
            @P("需要查询天气的城市名称，例如北京、杭州、上海") String city,
            @P(value = "查询日期，格式 yyyy-MM-dd，例如 2024-01-15。不传则查询当天实时天气",
               required = false) String date) {

        // ---- 限流检查 ----
        if (!rateLimiter.tryAcquire(RATE_LIMIT_KEY)) {
            return rateLimiter.limitExceededMessage(RATE_LIMIT_KEY);
        }

        if (city == null || city.isBlank()) {
            return "错误：城市名称不能为空";
        }

        if (city.length() > 50) {
            return "错误：城市名称过长，请使用城市简称";
        }

        // 解析日期参数（可选）
        LocalDate queryDate = null;
        if (date != null && !date.isBlank()) {
            try {
                queryDate = LocalDate.parse(date);
            } catch (DateTimeParseException e) {
                return "错误：日期格式错误，请使用 yyyy-MM-dd 格式，例如 2024-01-15";
            }
        }

        LocalDate today = LocalDate.now();

        try {
            Optional<JsonNode> result;

            if (queryDate == null || queryDate.equals(today)) {
                log.info("查询当前天气，city={}", city);
                result = openMeteoClient.getCurrentWeather(city);
            } else if (queryDate.isAfter(today)) {
                log.info("查询未来天气，city={}, date={}", city, date);
                result = openMeteoClient.getForecastWeather(city, date);
            } else {
                log.info("查询历史天气，city={}, date={}", city, date);
                result = openMeteoClient.getHistoryWeather(city, date);
            }

            if (result.isEmpty()) {
                return "未找到城市\"" + city + "\"的天气信息，请检查城市名称";
            }

            log.info("天气查询成功，city={}", city);
            return result.get().toString();

        } catch (Exception e) {
            log.error("天气查询失败，city={}", city, e);
            return "天气查询失败：" + e.getMessage();
        }
    }
}

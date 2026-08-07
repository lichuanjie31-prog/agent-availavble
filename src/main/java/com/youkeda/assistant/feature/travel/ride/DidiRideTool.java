package com.youkeda.assistant.feature.travel.ride;

import com.youkeda.assistant.platform.agent.runtime.concurrency.ToolRateLimiter;
import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/** 将受控的滴滴出行能力暴露给 Agent。 */
@Component
@ToolBean
@ConditionalOnProperty(name = "agent.didi.mcp.enabled", havingValue = "true")
public final class DidiRideTool {

    private final DidiRideGateway gateway;
    private final ToolRateLimiter rateLimiter;

    public DidiRideTool(DidiRideGateway gateway, ToolRateLimiter rateLimiter) {
        this.gateway = gateway;
        this.rateLimiter = rateLimiter;
    }

    @Tool("搜索滴滴地图地点并取得实时坐标。打车价格预估前必须分别搜索起点和终点；"
            + "不得使用模型记忆中的坐标。多个候选地点需要让用户确认。")
    public String searchDidiPlace(
            @P("地点关键词，例如北京西站") String keywords,
            @P("完整城市名称，例如北京市") String city,
            @P(value = "可选参考坐标，格式为经度,纬度", required = false) String location) {
        String error = requireText(keywords, "地点关键词");
        if (error != null) return error;
        error = requireText(city, "城市名称");
        if (error != null) return error;
        if (hasText(location) && !validLocation(location)) {
            return failure("参考坐标格式错误，应为经度,纬度");
        }
        if (!rateLimiter.tryAcquire("searchDidiPlace")) {
            return rateLimiter.limitExceededMessage("searchDidiPlace");
        }
        return gateway.searchPlace(keywords.trim(), city.trim(), trimToNull(location));
    }

    @Tool("查询滴滴可用车型和预估价格。所有坐标必须来自本轮 searchDidiPlace 的结果；"
            + "向用户展示车型和价格。用户未指定车型时继续生成通用 App 链接，不得自动选择车型。")
    public String estimateDidiRide(
            @P("起点经度，字符串格式") String fromLng,
            @P("起点纬度，字符串格式") String fromLat,
            @P("起点名称") String fromName,
            @P("终点经度，字符串格式") String toLng,
            @P("终点纬度，字符串格式") String toLat,
            @P("终点名称") String toName) {
        String error = validateRidePoints(
                fromLng, fromLat, fromName, toLng, toLat, toName);
        if (error != null) return error;
        if (!rateLimiter.tryAcquire("estimateDidiRide")) {
            return rateLimiter.limitExceededMessage("estimateDidiRide");
        }
        return gateway.estimateRide(fromLng.trim(), fromLat.trim(), fromName.trim(),
                toLng.trim(), toLat.trim(), toName.trim());
    }

    @Tool("生成滴滴 App 打车链接，由用户进入滴滴后确认下单。起终点坐标必须来自本轮地点搜索；"
            + "productCategory 只能使用价格预估返回的车型标识；用户未指定车型时留空。")
    public String generateDidiRideAppLink(
            @P("起点经度，字符串格式") String fromLng,
            @P("起点纬度，字符串格式") String fromLat,
            @P("终点经度，字符串格式") String toLng,
            @P("终点纬度，字符串格式") String toLat,
            @P(value = "用户明确选择的车型标识；未指定车型时留空",
                    required = false) String productCategory) {
        String error = validateCoordinate(fromLng, true, "起点经度");
        if (error != null) return error;
        error = validateCoordinate(fromLat, false, "起点纬度");
        if (error != null) return error;
        error = validateCoordinate(toLng, true, "终点经度");
        if (error != null) return error;
        error = validateCoordinate(toLat, false, "终点纬度");
        if (error != null) return error;
        if (!rateLimiter.tryAcquire("generateDidiRideAppLink")) {
            return rateLimiter.limitExceededMessage("generateDidiRideAppLink");
        }
        return gateway.generateRideAppLink(fromLng.trim(), fromLat.trim(),
                toLng.trim(), toLat.trim(), trimToNull(productCategory));
    }

    private static String validateRidePoints(
            String fromLng,
            String fromLat,
            String fromName,
            String toLng,
            String toLat,
            String toName) {
        String error = validateCoordinate(fromLng, true, "起点经度");
        if (error != null) return error;
        error = validateCoordinate(fromLat, false, "起点纬度");
        if (error != null) return error;
        error = requireText(fromName, "起点名称");
        if (error != null) return error;
        error = validateCoordinate(toLng, true, "终点经度");
        if (error != null) return error;
        error = validateCoordinate(toLat, false, "终点纬度");
        if (error != null) return error;
        return requireText(toName, "终点名称");
    }

    private static String validateCoordinate(String value, boolean longitude, String name) {
        String error = requireText(value, name);
        if (error != null) return error;
        try {
            BigDecimal coordinate = new BigDecimal(value.trim());
            BigDecimal limit = BigDecimal.valueOf(longitude ? 180 : 90);
            if (coordinate.abs().compareTo(limit) > 0) {
                return failure(name + "超出有效范围");
            }
            return null;
        } catch (NumberFormatException ignored) {
            return failure(name + "必须是字符串形式的数字");
        }
    }

    private static boolean validLocation(String location) {
        String[] parts = location.trim().split(",", -1);
        return parts.length == 2
                && validateCoordinate(parts[0], true, "经度") == null
                && validateCoordinate(parts[1], false, "纬度") == null;
    }

    private static String requireText(String value, String name) {
        return hasText(value) ? null : failure("缺少" + name);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String trimToNull(String value) {
        return hasText(value) ? value.trim() : null;
    }

    private static String failure(String message) {
        return "{\"success\":false,\"message\":\"" + message + "\"}";
    }
}

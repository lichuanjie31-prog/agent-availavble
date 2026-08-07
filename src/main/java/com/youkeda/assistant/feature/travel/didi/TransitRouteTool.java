package com.youkeda.assistant.feature.travel.didi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import com.youkeda.assistant.platform.agent.runtime.concurrency.ToolRateLimiter;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * ============================================================
 *  公交/地铁路线规划工具 (TransitRouteTool)
 * ============================================================
 *
 *  通过高德地图 API 查询城市内公交和地铁换乘路线。
 *
 *  工作流程:
 *  用户传入起点、终点、城市 → 地理编码(地址→坐标) → 公交路线规划 → 格式化返回
 *
 *  使用的 API:
 *  高德地图开放平台（公交路线规划 API）
 *  申请 Key：https://lbs.amap.com → 注册 → 创建应用 → 添加 Web 服务 API
 *
 * @author youkeda
 */
@Component
@ToolBean
public class TransitRouteTool {

    private static final Logger log = LoggerFactory.getLogger(TransitRouteTool.class);

    private static final String RATE_LIMIT_KEY = "transitRoute";

    private final TransitRouteClient client;
    private final ObjectMapper objectMapper;
    private final ToolRateLimiter rateLimiter;

    public TransitRouteTool(TransitRouteClient client, ToolRateLimiter rateLimiter) {
        this.client = client;
        this.objectMapper = new ObjectMapper();
        this.rateLimiter = rateLimiter;
    }

    @Tool("查询城市内公交和地铁的换乘路线规划方案。"
        + "当用户询问怎么坐公交或地铁从一个地方到另一个地方、公交路线、地铁路线时调用此工具。"
        + "数据来源于高德地图公交路线规划 API。")
    public String planTransitRoute(
            @P("起点名称，例如天安门、陆家嘴、杭州东站") String origin,
            @P("终点名称，例如故宫、人民广场、西湖") String destination,
            @P(value = "城市名称，例如北京、上海、杭州。不传则自动推断", required = false) String city) {

        // ---- 限流检查 ----
        if (!rateLimiter.tryAcquire(RATE_LIMIT_KEY)) {
            return rateLimiter.limitExceededMessage(RATE_LIMIT_KEY);
        }

        // ---- 参数校验 ----
        if (origin == null || origin.isBlank()) {
            return "错误：请输入起点名称，例如天安门、陆家嘴";
        }
        if (destination == null || destination.isBlank()) {
            return "错误：请输入终点名称，例如故宫、人民广场";
        }

        origin = origin.trim();
        destination = destination.trim();
        String cityParam = (city != null && !city.isBlank()) ? city.trim() : null;

        log.info("公交路线查询: {} → {}，城市：{}", origin, destination,
                cityParam != null ? cityParam : "自动推断");

        try {
            // ---- 地理编码：起点 ----
            JsonNode originGeo = client.geocode(origin, cityParam);
            if (originGeo == null) {
                return "未找到起点 \"" + origin + "\" 的位置信息，请尝试更具体的地名或加上城市名";
            }
            String originLocation = originGeo.path("location").asText("");
            if (originLocation.isBlank()) {
                return "起点 \"" + origin + "\" 的坐标解析失败，请尝试其他地址";
            }
            String[] originCoords = originLocation.split(",");
            double originLng = Double.parseDouble(originCoords[0]);
            double originLat = Double.parseDouble(originCoords[1]);

            // ---- 地理编码：终点 ----
            JsonNode destGeo = client.geocode(destination, cityParam);
            if (destGeo == null) {
                return "未找到终点 \"" + destination + "\" 的位置信息，请尝试更具体的地名或加上城市名";
            }
            String destLocation = destGeo.path("location").asText("");
            if (destLocation.isBlank()) {
                return "终点 \"" + destination + "\" 的坐标解析失败，请尝试其他地址";
            }
            String[] destCoords = destLocation.split(",");
            double destLng = Double.parseDouble(destCoords[0]);
            double destLat = Double.parseDouble(destCoords[1]);

            // ---- 公交路线规划 ----
            JsonNode routeResponse = client.planTransit(originLng, originLat, destLng, destLat, cityParam);
            if (routeResponse == null) {
                return "公交路线规划失败，请检查起终点地址或稍后重试";
            }

            // ---- 格式化结果 ----
            ObjectNode result = objectMapper.createObjectNode();
            result.put("origin", originGeo.path("formatted_address").asText(origin));
            result.put("destination", destGeo.path("formatted_address").asText(destination));

            JsonNode route = routeResponse.path("route");
            JsonNode transits = route.path("transits");
            ArrayNode plans = objectMapper.createArrayNode();

            if (transits.isArray() && !transits.isEmpty()) {
                int maxRoutes = Math.min(transits.size(), 5);
                for (int i = 0; i < maxRoutes; i++) {
                    JsonNode transit = transits.get(i);
                    ObjectNode plan = objectMapper.createObjectNode();
                    plan.put("方案", i + 1);

                    double cost = transit.path("cost").asDouble(0);
                    plan.put("预估费用", cost + "元");

                    int duration = transit.path("duration").asInt(0);
                    plan.put("总耗时", (duration / 60) + "分钟");

                    int distance = transit.path("distance").asInt(0);
                    plan.put("总距离", distance + "米");

                    int walkDistance = transit.path("walking_distance").asInt(0);
                    plan.put("步行距离", walkDistance + "米");

                    // 解析具体换乘步骤
                    JsonNode segments = transit.path("segments");
                    ArrayNode steps = objectMapper.createArrayNode();
                    if (segments.isArray()) {
                        for (JsonNode segment : segments) {
                            JsonNode busInfo = segment.path("bus");
                            JsonNode buslines = busInfo.path("buslines");
                            JsonNode walking = segment.path("walking");

                            if (buslines.isArray() && !buslines.isEmpty()) {
                                JsonNode busline = buslines.get(0);
                                ObjectNode step = objectMapper.createObjectNode();
                                step.put("type", busline.path("type").asText("公交"));
                                step.put("line", busline.path("name").asText(""));
                                String departure = busline.path("departure_stop").path("name").asText("");
                                String arrival = busline.path("arrival_stop").path("name").asText("");
                                step.put("from", departure);
                                step.put("to", arrival);
                                step.put("stops", busline.path("via_num").asInt(0) + "站");
                                steps.add(step);
                            } else {
                                int walkDist = walking.path("distance").asInt(0);
                                if (walkDist > 0) {
                                    ObjectNode step = objectMapper.createObjectNode();
                                    step.put("type", "步行");
                                    step.put("distance", walkDist + "米");
                                    step.put("duration", (walking.path("duration").asInt(0) / 60) + "分钟");
                                    steps.add(step);
                                }
                            }
                        }
                    }
                    if (!steps.isEmpty()) {
                        plan.set("换乘步骤", steps);
                    }

                    plans.add(plan);
                }
            } else {
                result.put("message", "未找到公交/地铁路线方案，可能起终点距离太近或无公共交通覆盖");
                return result.toString();
            }

            result.set("路线方案", plans);
            result.put("totalPlans", plans.size());

            log.info("公交路线查询成功: {} → {}，共 {} 个方案", origin, destination, plans.size());
            return result.toString();

        } catch (IllegalStateException e) {
            return "公交路线查询服务暂不可用：" + e.getMessage();
        } catch (NumberFormatException e) {
            return "坐标解析异常，请尝试其他地址格式";
        } catch (Exception e) {
            log.error("公交路线查询失败", e);
            return "公交路线查询失败，请稍后重试: " + e.getMessage();
        }
    }
}

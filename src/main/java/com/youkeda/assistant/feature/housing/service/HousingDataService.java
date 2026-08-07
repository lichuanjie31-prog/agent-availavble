package com.youkeda.assistant.feature.housing.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.feature.housing.HousingDecisionProperties;
import com.youkeda.assistant.feature.housing.HousingDecisionState;
import com.youkeda.assistant.feature.housing.tool.aroundsearch.AroundSearchTool;
import com.youkeda.assistant.feature.chat.tool.document.CreateDocumentTool;
import com.youkeda.assistant.feature.chat.tool.document.DocumentResult;
import com.youkeda.assistant.feature.housing.tool.HousingCandidate;
import com.youkeda.assistant.feature.housing.tool.HousingCriterion;
import com.youkeda.assistant.feature.housing.tool.HousingScore;
import com.youkeda.assistant.feature.housing.tool.HousingScoreTool;
import com.youkeda.assistant.feature.travel.didi.TransitRouteTool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 租房/购房决策数据服务
 */
@Service
public class HousingDataService {

    private static final Logger log = LoggerFactory.getLogger(HousingDataService.class);
    private static final long CACHE_TTL_MILLIS = Duration.ofMinutes(5).toMillis();
    private static final int MAX_CACHE_ENTRIES = 512;

    private final AroundSearchTool aroundSearchTool;
    private final TransitRouteTool transitRouteTool;
    private final HousingScoreTool housingScoreTool;
    private final CreateDocumentTool createDocumentTool;
    private final ObjectMapper objectMapper;
    private final HousingDecisionProperties properties;
    private final ConcurrentHashMap<String, CacheEntry> queryCache = new ConcurrentHashMap<>();
    private final ThreadLocal<MutableTrace> trace = new ThreadLocal<>();

    public HousingDataService(AroundSearchTool aroundSearchTool,
                              TransitRouteTool transitRouteTool,
                              HousingScoreTool housingScoreTool,
                              CreateDocumentTool createDocumentTool,
                              ObjectMapper objectMapper,
                              HousingDecisionProperties properties) {
        this.aroundSearchTool = aroundSearchTool;
        this.transitRouteTool = transitRouteTool;
        this.housingScoreTool = housingScoreTool;
        this.createDocumentTool = createDocumentTool;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public String querySurrounding(String address, String category, int radius) {
        String key = cacheKey("around", address, category, String.valueOf(radius));
        return cached(key, "searchAround", () -> executeWithRetry(
                () -> aroundSearchTool.searchAround(address, category, radius),
                "周边配套查询", address + "-" + category));
    }

    public String queryTransit(String origin, String destination, String city) {
        String key = cacheKey("transit", origin, destination, city);
        return cached(key, "planTransitRoute", () -> executeWithRetry(
                () -> transitRouteTool.planTransitRoute(origin, destination, city),
                "通勤路线查询", origin + "-" + destination));
    }

    private String cached(String key, String toolName, Supplier<String> loader) {
        long now = System.currentTimeMillis();
        CacheEntry value = queryCache.compute(key, (ignored, existing) -> {
            if (existing != null && existing.expiresAt() > now) return existing;
            recordToolCall(toolName);
            return new CacheEntry(loader.get(), now + CACHE_TTL_MILLIS);
        });
        if (queryCache.size() > MAX_CACHE_ENTRIES) {
            queryCache.entrySet().removeIf(entry -> entry.getValue().expiresAt() <= now);
        }
        return value.value();
    }

    private static String cacheKey(String operation, String... parts) {
        return operation + ":" + java.util.Arrays.stream(parts)
                .map(value -> value == null ? "" : value.trim().toLowerCase(Locale.ROOT))
                .collect(java.util.stream.Collectors.joining("|"));
    }

    public List<HousingScore> scoreCandidates(List<HousingCandidate> candidates, List<HousingCriterion> criteria) {
        try {
            recordToolCall("scoreHousingCandidates");
            String candidatesJson = objectMapper.writeValueAsString(candidates);
            String criteriaJson = objectMapper.writeValueAsString(criteria);
            String result = executeWithRetry(() -> housingScoreTool.scoreHousingCandidates(candidatesJson, criteriaJson),
                    "房源评分", candidates.size() + "个房源");
            return objectMapper.readValue(result, new TypeReference<>() {
            });
        } catch (Exception e) {
            log.error("房源评分失败", e);
            throw new RuntimeException("房源评分失败: " + e.getMessage(), e);
        }
    }

    public String createReportDocument(String title, String content, String category) {
        DocumentResult result = createDocumentTool.createDocument(title, content, category);
        if (result == null || !result.success()) {
            log.warn("文档创建失败: {}", result == null ? "null" : result.message());
            return null;
        }
        return result.filePath();
    }

    public HousingDecisionState.TransitInfo parseTransitInfo(String rawResult, int commuteLimitMinutes) {
        HousingDecisionState.TransitInfo info = new HousingDecisionState.TransitInfo();
        info.setRawResult(rawResult);

        if (rawResult == null || rawResult.isBlank()) {
            return info;
        }

        try {
            JsonNode root = objectMapper.readTree(rawResult);
            JsonNode plans = root.path("路线方案");
            if (plans.isArray() && !plans.isEmpty()) {
                JsonNode best = plans.get(0);
                parseDuration(best.path("总耗时").asText(""), info);
                info.setCost(parseCost(best.path("预估费用").asText("0")));
                info.setTransferCount(countTransfers(best));
            }
        } catch (Exception e) {
            log.warn("通勤信息解析失败: {}", e.getMessage());
        }

        info.setExceedsLimit(info.getDurationMinutes() > commuteLimitMinutes);
        return info;
    }

    private void parseDuration(String durationText, HousingDecisionState.TransitInfo info) {
        if (durationText == null || durationText.isBlank()) {
            return;
        }
        try {
            String cleaned = durationText.replaceAll("[^0-9]", "");
            if (!cleaned.isEmpty()) {
                info.setDurationMinutes(Integer.parseInt(cleaned));
            }
        } catch (NumberFormatException e) {
            log.warn("通勤时间解析失败: {}", durationText);
        }
    }

    private double parseCost(String costText) {
        if (costText == null || costText.isBlank()) {
            return 0;
        }
        try {
            return Double.parseDouble(costText.replaceAll("[^0-9.]", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private int countTransfers(JsonNode plan) {
        JsonNode steps = plan.path("换乘步骤");
        if (!steps.isArray()) {
            return 0;
        }
        int transferCount = 0;
        for (JsonNode step : steps) {
            String type = step.path("type").asText("");
            if (type.contains("公交") || type.contains("地铁")) {
                transferCount++;
            }
        }
        return Math.max(0, transferCount - 1);
    }

    private String executeWithRetry(ToolCall call, String operation, String context) {
        int maxRetries = properties.getMaxRetries();
        Exception lastException = null;
        for (int i = 0; i <= maxRetries; i++) {
            try {
                String result = call.execute();
                if (isTerminalToolResult(result)) {
                    log.info("{}终止重试: {}", operation, context);
                    return result;
                }
                log.debug("{}成功: {}", operation, context);
                return result;
            } catch (Exception e) {
                lastException = e;
                log.warn("{}失败，第{}次重试: {}，原因: {}", operation, i + 1, context, e.getMessage());
            }
        }
        throw new RuntimeException(operation + "失败: " + context + "，原因: " + lastException.getMessage(), lastException);
    }

    @FunctionalInterface
    private interface ToolCall {
        String execute();
    }

    public void beginTrace() {
        trace.set(new MutableTrace());
    }

    public TraceSnapshot takeTrace() {
        MutableTrace current = trace.get();
        trace.remove();
        return current == null
                ? new TraceSnapshot(0, Set.of())
                : new TraceSnapshot(current.toolCalls, Set.copyOf(current.toolNames));
    }

    private void recordToolCall(String toolName) {
        MutableTrace current = trace.get();
        if (current == null) return;
        current.toolCalls++;
        current.toolNames.add(toolName);
    }

    private static boolean isTerminalToolResult(String result) {
        return result != null && result.contains("\"terminal\":true");
    }

    private record CacheEntry(String value, long expiresAt) {}

    public record TraceSnapshot(int toolCalls, Set<String> toolNames) {}

    private static final class MutableTrace {
        private int toolCalls;
        private final Set<String> toolNames = new LinkedHashSet<>();
    }
}

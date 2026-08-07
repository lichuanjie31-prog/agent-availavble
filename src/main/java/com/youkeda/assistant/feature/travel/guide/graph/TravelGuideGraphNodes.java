package com.youkeda.assistant.feature.travel.guide.graph;

import com.youkeda.assistant.platform.agent.workflow.graph.AgentNode;
import com.youkeda.assistant.platform.agent.workflow.graph.NodeOutcome;
import com.youkeda.assistant.platform.agent.workflow.react.ReActSignals;
import com.youkeda.assistant.feature.chat.tool.search.WebSearchTool;
import com.youkeda.assistant.feature.travel.didi.TransitRouteTool;
import com.youkeda.assistant.feature.chat.tool.weather.WeatherTool;
import com.youkeda.assistant.feature.travel.guide.TravelGuideProperties;
import com.youkeda.assistant.feature.travel.guide.TravelIntentType;
import com.youkeda.assistant.feature.travel.guide.domain.TravelGuideState;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.output.Response;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 旅行攻略状态图节点定义。
 */
public final class TravelGuideGraphNodes {

    // --- Signal constants ---
    public static final String INTENT_TRIP = "intent_trip";
    public static final String INTENT_TICKET = "intent_ticket";
    public static final String INTENT_TRANSIT = "intent_transit";
    public static final String INTENT_GENERAL = "intent_general";
    public static final String DATA_COLLECTED = "data_collected";
    public static final String GENERATED = "generated";
    public static final String SEARCH_DONE = "search_done";

    // --- Node IDs ---
    public static final String PARSE = "travel_parse";
    public static final String OBSERVE = "travel_observe";
    public static final String REASON = "travel_reason";
    public static final String ACT_SEARCH = "travel_search";
    public static final String GENERATE = "travel_generate";
    public static final String SEARCH_TICKET = "travel_search_ticket";
    public static final String SEARCH_TRANSIT = "travel_search_transit";
    public static final String SEARCH_GENERAL = "travel_search_general";
    public static final String GENERATE_TICKET = "travel_generate_ticket";
    public static final String GENERATE_GENERAL = "travel_generate_general";

    private static final Logger log = LoggerFactory.getLogger(TravelGuideGraphNodes.class);

    // --- Intent parsing patterns ---
    private static final List<String> TICKET_KEYWORDS = List.of(
            "门票", "票价", "多少钱", "订票", "预约", "价格",
            "机票", "火车票", "航班", "高铁票", "动车票", "车票");
    private static final List<String> TRANSIT_KEYWORDS = List.of(
            "怎么去", "路线", "公交", "地铁", "怎么走", "怎么坐车", "交通", "坐几路");
    private static final List<String> PLANNING_KEYWORDS = List.of(
            "攻略", "行程", "规划", "推荐", "旅游", "玩", "景点", "美食",
            "去吃", "好玩", "去哪里", "去哪儿");
    private static final Pattern PATTERN_FROM_TO = Pattern.compile(
            "从\\s*(.+?)\\s*(?:到|怎么去|如何去|前往)\\s*(.+?)"
                    + "(?:怎么去|怎么走|如何走|的路线|"
                    + "的?(?:公共交通|公交|地铁|交通)路线|$|，|。|！|？)");
    private static final Pattern PATTERN_GO_TO = Pattern.compile(
            "(?:去|到|游玩|旅游|逛逛)(.+?)(?:的|玩|旅游|攻略|行程|推荐|几天|天|旅游|$)");
    private static final Pattern PATTERN_TICKET_PREFIX = Pattern.compile(
            "(.+?)(?:门票|票价|多少钱|订票|价格|收费)");

    // --- LLM prompt ---
    private static final String GUIDE_SYSTEM_PROMPT = """
            你是一个专业的旅游攻略编辑。根据下面提供的原始搜索结果，生成一份结构清晰、语言生动的旅游攻略。

            【格式要求】
            1. 用中文回复，语言亲切自然
            2. 按以下板块组织内容（有则写，没有的板块跳过）：
               - 🏛 【必去景点】每个景点配简要说明
               - 🍜 【特色美食】推荐理由
               - 🌤 【天气信息】当前/近期天气
               - 🏨 【住宿建议】区域推荐
               - 💡 【实用贴士】交通、最佳时间等
            3. 如搜索结果中信息不足，如实告知，不要编造
            4. 如果有行程天数信息，按天给出建议安排
            5. 直接输出攻略，不要额外解释

            【原始数据】
            """;

    private TravelGuideGraphNodes() {
    }

    /**
     * 解析意图和目的地的入口节点。
     */
    public static AgentNode<TravelGuideState> parseInput() {
        return node(PARSE, (context, state) -> {
            String input = state.input();
            if (input == null || input.isBlank()) {
                return NodeOutcome.fail(state, "请告诉我你想去哪里旅游");
            }
            TravelIntentType intent = parseIntent(input);
            String destination = extractDestination(input);
            TravelGuideState updated = TravelGuideState.from(input, destination, intent);
            String signal = switch (intent) {
                case TRIP_PLANNING -> INTENT_TRIP;
                case TICKET_QUERY -> INTENT_TICKET;
                case TRANSIT_QUERY -> INTENT_TRANSIT;
                case GENERAL_QUERY -> INTENT_GENERAL;
            };
            return NodeOutcome.continueWith(updated, signal);
        });
    }

    // --- ReAct nodes for TRIP_PLANNING ---

    public static AgentNode<TravelGuideState> observe() {
        return node(OBSERVE, (context, state) ->
                NodeOutcome.continueWith(state, ReActSignals.OBSERVED));
    }

    public static AgentNode<TravelGuideState> reason(TravelGuideProperties properties) {
        int maxSearches = 3; // 景点、美食、天气；与 15 步执行预算保持一致
        return node(REASON, (context, state) -> {
            if (state.collectedData().size() >= maxSearches) {
                return NodeOutcome.continueWith(state, GENERATED);
            }
            return NodeOutcome.continueWith(state, ReActSignals.CALL_TOOLS);
        });
    }

    public static AgentNode<TravelGuideState> actSearch(
            WebSearchTool webSearchTool, WeatherTool weatherTool) {
        return node(ACT_SEARCH, (context, state) -> {
            String destination = state.destination();
            Map<String, String> data = new LinkedHashMap<>(state.collectedData());
            int attempt = state.searchAttempts();
            String result = switch (attempt) {
                case 0 -> safeSearch(webSearchTool, destination + " 必去景点推荐 旅游攻略 2026", 5);
                case 1 -> safeSearch(webSearchTool, destination + " 特色美食推荐 必吃", 5);
                case 2 -> safeGetWeather(weatherTool, destination);
                case 3 -> safeSearch(webSearchTool, destination + " 旅游住宿推荐 住哪里方便", 3);
                default -> "";
            };
            String key = switch (attempt) {
                case 0 -> "景点攻略";
                case 1 -> "特色美食";
                case 2 -> "天气信息";
                case 3 -> "住宿推荐";
                default -> "其他";
            };
            data.put(key, result);
            TravelGuideState updated = new TravelGuideState(
                    state.input(), destination, state.intent(),
                    data, state.result(), attempt + 1);
            return NodeOutcome.continueWith(updated, ReActSignals.ACTED);
        });
    }

    // --- Simple search nodes for non-trip intents ---

    public static AgentNode<TravelGuideState> searchTicket(WebSearchTool webSearchTool) {
        return node(SEARCH_TICKET, (context, state) -> {
            String input = state.input();
            String query;
            if (containsAny(input, List.of("机票", "航班", "飞机"))) {
                query = input.replaceAll("[?？]", "").trim() + " 价格 2026";
            } else if (containsAny(input, List.of("火车票", "高铁", "动车", "车票"))) {
                query = input.replaceAll("[?？]", "").trim() + " 票价 时刻表";
            } else if (!state.destination().isBlank()) {
                query = state.destination() + " 门票价格 2026";
            } else {
                query = input;
            }
            String raw = safeSearch(webSearchTool, query, 5);
            return NodeOutcome.continueWith(state.withCollectedData("票务信息", raw), DATA_COLLECTED);
        });
    }

    public static AgentNode<TravelGuideState> searchTransit(
            WebSearchTool webSearchTool, TransitRouteTool transitRouteTool) {
        return node(SEARCH_TRANSIT, (context, state) -> {
            String input = state.input();
            Matcher matcher = PATTERN_FROM_TO.matcher(input);
            String transitResult;
            if (matcher.find()) {
                String origin = cleanTransitPlace(matcher.group(1));
                String dest = cleanTransitPlace(matcher.group(2));
                transitResult = safeTransit(transitRouteTool, webSearchTool, origin, dest);
            } else {
                transitResult = safeSearch(webSearchTool, input + " 交通路线", 5);
            }
            return NodeOutcome.complete(state.withResult(transitResult), transitResult, 0);
        });
    }

    public static AgentNode<TravelGuideState> searchGeneral(WebSearchTool webSearchTool) {
        return node(SEARCH_GENERAL, (context, state) -> {
            String searchTerm = !state.destination().isBlank()
                    ? state.destination() + " 旅游推荐" : state.input();
            String raw = safeSearch(webSearchTool, searchTerm, 5);
            return NodeOutcome.continueWith(state.withCollectedData("旅游信息", raw), DATA_COLLECTED);
        });
    }

    // --- Generate nodes ---

    public static AgentNode<TravelGuideState> generateTrip(ChatLanguageModel chatModel) {
        return node(GENERATE, (context, state) -> {
            String result = formatTravelGuide(chatModel, state);
            return NodeOutcome.complete(state.withResult(result), result, estimateTokens(result));
        });
    }

    public static AgentNode<TravelGuideState> generateTicket(ChatLanguageModel chatModel) {
        return node(GENERATE_TICKET, (context, state) -> {
            String raw = state.collectedData().getOrDefault("票务信息", "");
            String result;
            if (chatModel != null) {
                String prompt = "用户查询票务信息：" + state.input()
                        + "\n\n以下是搜索结果，请整理后回复用户（包含价格、时间、购票建议）：\n" + raw;
                result = safeLlmCall(chatModel, prompt);
                if (result != null) {
                    return NodeOutcome.complete(state.withResult(result), result, estimateTokens(result));
                }
            }
            result = "【票务信息】\n" + raw;
            return NodeOutcome.complete(state.withResult(result), result, estimateTokens(result));
        });
    }

    public static AgentNode<TravelGuideState> generateGeneral(ChatLanguageModel chatModel) {
        return node(GENERATE_GENERAL, (context, state) -> {
            String raw = state.collectedData().getOrDefault("旅游信息", "");
            String result;
            if (chatModel != null) {
                String prompt = "用户咨询旅游信息：" + state.input()
                        + "\n\n以下是搜索结果，请整理成简洁的推荐回复：\n" + raw;
                result = safeLlmCall(chatModel, prompt);
                if (result != null) {
                    return NodeOutcome.complete(state.withResult(result), result, estimateTokens(result));
                }
            }
            result = "【旅游信息】\n" + raw;
            return NodeOutcome.complete(state.withResult(result), result, estimateTokens(result));
        });
    }

    // --- Helper methods ---

    private static AgentNode<TravelGuideState> node(
            String id, NodeBehavior behavior) {
        return new AgentNode<>() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public NodeOutcome<TravelGuideState> execute(
                    NodeContext context, TravelGuideState state) {
                return behavior.execute(context, state);
            }
        };
    }

    private static TravelIntentType parseIntent(String input) {
        String lower = input.toLowerCase();
        if (containsAny(lower, TICKET_KEYWORDS)) return TravelIntentType.TICKET_QUERY;
        if (containsAny(lower, TRANSIT_KEYWORDS)) return TravelIntentType.TRANSIT_QUERY;
        if (containsAny(lower, PLANNING_KEYWORDS)) return TravelIntentType.TRIP_PLANNING;
        return TravelIntentType.GENERAL_QUERY;
    }

    private static String extractDestination(String input) {
        Matcher fromTo = PATTERN_FROM_TO.matcher(input);
        if (fromTo.find()) {
            String dest = cleanTransitPlace(fromTo.group(2));
            if (!dest.isBlank()) return dest;
        }
        Matcher goTo = PATTERN_GO_TO.matcher(input);
        if (goTo.find()) {
            String dest = goTo.group(1).trim();
            if (!dest.isBlank()) return dest;
        }
        Matcher ticketPrefix = PATTERN_TICKET_PREFIX.matcher(input);
        if (ticketPrefix.find()) {
            String dest = ticketPrefix.group(1).trim();
            if (!dest.isBlank()) return dest;
        }
        return "";
    }

    private static String cleanTransitPlace(String place) {
        return place == null ? "" : place.trim()
                .replaceFirst("的?(?:公共交通|公交|地铁|交通)(?:路线)?$", "")
                .replaceFirst("的路线$", "")
                .trim();
    }

    private static boolean containsAny(String text, List<String> keywords) {
        for (String kw : keywords) {
            if (text.contains(kw)) return true;
        }
        return false;
    }

    private static String safeSearch(WebSearchTool tool, String query, int maxResults) {
        try {
            String result = tool.searchWeb(query, null, maxResults);
            return result != null ? result : "（暂无搜索结果）";
        } catch (Exception e) {
            log.warn("Web搜索失败，query={}", query, e);
            return "（搜索服务暂不可用）";
        }
    }

    private static String safeGetWeather(WeatherTool tool, String city) {
        try {
            String result = tool.getWeather(city, null);
            return result != null ? result : "（暂无天气数据）";
        } catch (Exception e) {
            log.warn("天气查询失败，city={}", city, e);
            return "（天气服务暂不可用）";
        }
    }

    private static String safeTransit(
            TransitRouteTool transitTool, WebSearchTool webSearchTool,
            String origin, String destination) {
        try {
            String routeResult = transitTool.planTransitRoute(origin, destination, null);
            if (routeResult != null && !routeResult.isBlank()
                    && !routeResult.contains("未配置") && !routeResult.contains("Key")
                    && !routeResult.contains("错误") && !routeResult.startsWith("系统未配置")) {
                return TransitRouteResponseFormatter.format(routeResult);
            }
        } catch (Exception e) {
            log.warn("高德公交路线查询失败：{} → {}", origin, destination, e);
        }
        String fallback = safeSearch(webSearchTool,
                origin + " 到 " + destination + " 怎么去 公交 地铁", 5);
        return "【交通路线提示】\n(高德地图公交查询暂不可用，以下为网络搜索结果供参考)\n" + fallback;
    }

    private static String formatTravelGuide(ChatLanguageModel chatModel, TravelGuideState state) {
        if (chatModel != null) {
            StringBuilder promptBuilder = new StringBuilder();
            promptBuilder.append("### 目的地：").append(state.destination()).append("\n\n");
            promptBuilder.append("### 用户要求：").append(state.input()).append("\n\n");
            promptBuilder.append("### 搜索结果汇总：\n");
            for (Map.Entry<String, String> entry : state.collectedData().entrySet()) {
                promptBuilder.append("--- ").append(entry.getKey()).append(" ---\n");
                promptBuilder.append(entry.getValue()).append("\n\n");
            }
            String llmResult = safeLlmCall(chatModel, promptBuilder.toString());
            if (llmResult != null) return llmResult;
        }
        return formatGuideTemplate(state);
    }

    private static String formatGuideTemplate(TravelGuideState state) {
        StringBuilder sb = new StringBuilder();
        sb.append("【").append(state.destination()).append("旅游攻略】\n\n");
        Map<String, String> sectionHeaders = Map.of(
                "景点攻略", "🏛 必去景点",
                "特色美食", "🍜 特色美食",
                "天气信息", "🌤 天气信息",
                "住宿推荐", "🏨 住宿推荐");
        for (Map.Entry<String, String> entry : state.collectedData().entrySet()) {
            String sectionData = entry.getValue();
            if (sectionData.isBlank() || sectionData.contains("暂无")) continue;
            if (sectionData.contains("配额已用完") || sectionData.contains("次数已达上限")) {
                sb.append("⚠️ ").append(sectionData).append("\n\n");
                continue;
            }
            String header = sectionHeaders.getOrDefault(entry.getKey(), entry.getKey());
            sb.append(header).append("\n").append(sectionData).append("\n\n");
        }
        return sb.toString().trim();
    }

    private static String safeLlmCall(ChatLanguageModel chatModel, String userPrompt) {
        if (chatModel == null) return null;
        try {
            List<ChatMessage> messages = List.of(
                    SystemMessage.from(GUIDE_SYSTEM_PROMPT),
                    UserMessage.from(userPrompt));
            Response<AiMessage> response = chatModel.generate(messages);
            String result = response.content().text();
            return (result != null && !result.isBlank()) ? result : null;
        } catch (Exception e) {
            log.warn("LLM 攻略生成失败，降级到模板", e);
            return null;
        }
    }

    private static long estimateTokens(String text) {
        return text == null ? 0 : text.length() / 3;
    }

    @FunctionalInterface
    private interface NodeBehavior {
        NodeOutcome<TravelGuideState> execute(
                AgentNode.NodeContext context, TravelGuideState state);
    }
}

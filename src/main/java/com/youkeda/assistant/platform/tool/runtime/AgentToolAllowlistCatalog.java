package com.youkeda.assistant.platform.tool.runtime;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 每个 Agent 的显式 Tool 白名单，集中维护真实方法名。 */
@Component
public final class AgentToolAllowlistCatalog {

    public static final String CHAT_AGENT = "chat-agent";
    public static final String LEARNING_AGENT = "learning-agent";
    public static final String BRIEFING_AGENT = "briefing-agent";
    public static final String HOUSING_AGENT = "housing-agent";
    public static final String TRAVEL_AGENT = "travel-agent";
    public static final String UNKNOWN_AGENT = "unknown-agent";

    private static final Set<String> MINIMAL_SAFE_TOOLS = Set.of(
            "calculateExpression", "getCurrentDateTime");

    private final Map<String, Set<String>> allowlists;

    public AgentToolAllowlistCatalog() {
        Map<String, Set<String>> configured = new LinkedHashMap<>();
        configured.put(CHAT_AGENT, ordered(
                "calculateExpression", "getCurrentDateTime", "getWeather",
                "getExchangeRate", "searchWeb", "searchKnowledge",
                "saveMemory", "searchMemory", "listMemories", "deleteMemory",
                "calculatePercentage", "convertMeasurementUnit", "calculateNumberStatistics",
                "parseNaturalDateTime", "calculateDuration", "convert", "getImage",
                "optimize", "getGameInfo", "getMyLibrary", "getRecentlyPlayed",
                "generateHeatmap", "generateMyLibraryHeatmap", "getDailyFortune",
                "getOilPrice", "estimateCalories", "searchNews", "queryPhone",
                "createDocument", "browserOpen", "browserClickText", "browserFill",
                "browserReadPage", "browserGoBack", "browserClose", "searchFile",
                "register", "launch", "listCommands", "recommendRecipes", "calculateBmi",
                "createReminder", "listReminders", "cancelReminder", "getRepoInfo",
                "studyCoach", "searchDidiPlace", "estimateDidiRide",
                "generateDidiRideAppLink", "submitLarkApproval",
                "getLarkApprovalDefinition", "connectNotion",
                "getNotionConnectionStatus", "disconnectNotion",
                "saveConversationNote", "searchLiepinJobs", "readLiepinJob"));
        configured.put(LEARNING_AGENT, ordered(
                "studyCoach", "searchKnowledge", "searchWeb",
                "getCurrentDateTime", "calculateExpression"));
        configured.put(BRIEFING_AGENT, ordered(
                "searchWeb", "searchNews", "getWeather"));
        configured.put(HOUSING_AGENT, ordered(
                "scoreHousingCandidates", "searchAround", "planTransitRoute",
                "getWeather", "calculateExpression"));
        configured.put(TRAVEL_AGENT, ordered(
                "searchAround", "planTransitRoute", "getWeather",
                "searchWeb", "getExchangeRate"));
        allowlists = Map.copyOf(configured);
    }

    public Set<String> allowedTools(String agentId) {
        return allowlists.getOrDefault(agentId, MINIMAL_SAFE_TOOLS);
    }

    public boolean isKnownAgent(String agentId) {
        return allowlists.containsKey(agentId);
    }

    public Map<String, Set<String>> all() {
        return allowlists;
    }

    public Set<String> minimalSafeTools() {
        return MINIMAL_SAFE_TOOLS;
    }

    private static Set<String> ordered(String... names) {
        return Set.copyOf(List.of(names));
    }
}

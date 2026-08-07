package com.youkeda.assistant.platform.tool.runtime;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

/** 为现有 Tool 补充所有权、安全级别和分类元数据。 */
@Component
public final class ToolMetadataCatalog {

    private static final Set<String> SENSITIVE = Set.of(
            "launch", "register", "createDocument", "deleteMemory");

    private static final Map<String, String> OWNERS = Map.ofEntries(
            Map.entry("studyCoach", "learning"),
            Map.entry("scoreHousingCandidates", "housing"),
            Map.entry("searchAround", "travel"),
            Map.entry("planTransitRoute", "travel"),
            Map.entry("searchDidiPlace", "travel"),
            Map.entry("estimateDidiRide", "travel"),
            Map.entry("generateDidiRideAppLink", "travel"),
            Map.entry("searchLiepinJobs", "career"),
            Map.entry("readLiepinJob", "career"),
            Map.entry("searchNews", "briefing"),
            Map.entry("createBriefing", "briefing"),
            Map.entry("searchKnowledge", "knowledge"));

    public String ownerFeature(String toolName) {
        return OWNERS.getOrDefault(toolName, "chat");
    }

    public String category(String toolName) {
        if (toolName.startsWith("browser")) return "browser";
        if (toolName.toLowerCase(java.util.Locale.ROOT).contains("memory")) return "memory";
        if (toolName.contains("Route") || toolName.contains("Around")) return "travel";
        if (toolName.contains("Search") || toolName.startsWith("search")) return "search";
        if (toolName.contains("Reminder")) return "reminder";
        return ownerFeature(toolName);
    }

    public boolean sensitive(String toolName) {
        return SENSITIVE.contains(toolName);
    }
}

package com.youkeda.assistant.platform.agent.runtime.internal;

import com.youkeda.assistant.platform.tool.runtime.AgentToolAllowlistCatalog;
import com.youkeda.assistant.platform.agent.runtime.AgentDefinition;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.Set;

/** 集中维护 Runtime 定义，避免限制散落在 AgentLoop。 */
@Component
public final class AgentDefinitionCatalog {
    public static final String CHAT_AGENT = AgentToolAllowlistCatalog.CHAT_AGENT;

    private final AgentToolAllowlistCatalog tools;
    private final Map<String, Profile> profiles = Map.ofEntries(
            Map.entry(CHAT_AGENT, new Profile(AgentDefinition.ExecutionKind.AGENT,
                    6, Duration.ofSeconds(250), AgentToolAllowlistCatalog.CHAT_AGENT)),
            Map.entry("study_coach", new Profile(AgentDefinition.ExecutionKind.AGENT,
                    6, Duration.ofSeconds(250), AgentToolAllowlistCatalog.LEARNING_AGENT)),
            Map.entry("smart_briefing", new Profile(AgentDefinition.ExecutionKind.WORKFLOW,
                    20, Duration.ofMinutes(3), AgentToolAllowlistCatalog.BRIEFING_AGENT)),
            Map.entry("housing_decision", new Profile(AgentDefinition.ExecutionKind.WORKFLOW,
                    12, Duration.ofMinutes(2), AgentToolAllowlistCatalog.HOUSING_AGENT)),
            Map.entry("travel_guide", new Profile(AgentDefinition.ExecutionKind.WORKFLOW,
                    12, Duration.ofMinutes(2), AgentToolAllowlistCatalog.TRAVEL_AGENT)),
            Map.entry("course_material_indexing", new Profile(AgentDefinition.ExecutionKind.WORKFLOW,
                    12, Duration.ofMinutes(3), AgentToolAllowlistCatalog.LEARNING_AGENT)),
            Map.entry("daily_study_task", scheduled()),
            Map.entry("weekly_learning_review", scheduled()),
            Map.entry("exam_sprint_review", scheduled()));

    public AgentDefinitionCatalog(AgentToolAllowlistCatalog tools) {
        this.tools = tools;
    }

    public AgentDefinition definition(String agentId) {
        Profile profile = profiles.getOrDefault(agentId,
                new Profile(AgentDefinition.ExecutionKind.WORKFLOW,
                        8, Duration.ofMinutes(2), AgentToolAllowlistCatalog.UNKNOWN_AGENT));
        return new AgentDefinition(agentId, profile.kind(), "", profile.maxSteps(),
                profile.timeout(), allowedSkills(agentId), tools.allowedTools(profile.toolProfile()),
                AgentDefinition.CheckpointPolicy.ON_PENDING);
    }

    private static Set<String> allowedSkills(String agentId) {
        return switch (agentId) {
            case "study_coach" -> Set.of("study-coach");
            case "travel_guide" -> Set.of("travel-guide");
            case "housing_decision" -> Set.of("housing-decision");
            default -> Set.of();
        };
    }

    private static Profile scheduled() {
        return new Profile(AgentDefinition.ExecutionKind.SCHEDULED_JOB,
                1, Duration.ofMinutes(5), AgentToolAllowlistCatalog.UNKNOWN_AGENT);
    }

    private record Profile(AgentDefinition.ExecutionKind kind, int maxSteps,
                           Duration timeout, String toolProfile) {}
}

package com.youkeda.assistant.infrastructure.qwen.langgraph.node;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.infrastructure.qwen.langgraph.AgentState;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.internal.Json;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 保证打车回复中的链接确实来自滴滴 MCP。 */
final class DidiRideLinkEnforcer {

    private static final String SKILL_ID = "ride-hailing";
    private static final String ESTIMATE_TOOL = "estimateDidiRide";
    private static final String LINK_TOOL = "generateDidiRideAppLink";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final Pattern URL_PATTERN = Pattern.compile(
            "(?i)(?:https?://|didi://)[^\\s\\\"<>}]+");

    private DidiRideLinkEnforcer() {
    }

    static AiMessage forceLinkCall(
            String skillId, AgentState state, AiMessage candidate) {
        if (!SKILL_ID.equals(skillId) || candidate.hasToolExecutionRequests()
                || executed(state, LINK_TOOL)) {
            return candidate;
        }
        Optional<String> estimateArguments = state.executedToolSignatures().stream()
                .filter(signature -> signature.startsWith(ESTIMATE_TOOL + ":"))
                .map(signature -> signature.substring(ESTIMATE_TOOL.length() + 1))
                .findFirst();
        if (estimateArguments.isEmpty()) return candidate;

        Map<String, Object> estimate = parseArguments(estimateArguments.get());
        Map<String, Object> link = new LinkedHashMap<>();
        if (!copy(estimate, link, "fromLng", "from_lng")
                || !copy(estimate, link, "fromLat", "from_lat")
                || !copy(estimate, link, "toLng", "to_lng")
                || !copy(estimate, link, "toLat", "to_lat")) {
            return candidate;
        }
        link.put("productCategory", "");
        String callId = "didi-link-" + state.turnId() + "-" + state.iterationCount();
        ToolExecutionRequest request = ToolExecutionRequest.builder()
                .id(callId)
                .name(LINK_TOOL)
                .arguments(Json.toJson(link))
                .build();
        return AiMessage.from(request);
    }

    static String ensureVerifiedLink(
            String skillId, String candidate, List<ChatMessage> history) {
        if (!SKILL_ID.equals(skillId)) return candidate;
        Optional<String> verified = latestVerifiedLink(history);
        if (verified.isEmpty() || candidate.contains(verified.get())) return candidate;
        String withoutUnverifiedUrls = URL_PATTERN.matcher(candidate).replaceAll("").trim();
        return withoutUnverifiedUrls + "\n\n打开滴滴确认行程：\n" + verified.get();
    }

    private static Optional<String> latestVerifiedLink(List<ChatMessage> history) {
        ListIterator<ChatMessage> iterator = history.listIterator(history.size());
        while (iterator.hasPrevious()) {
            ChatMessage message = iterator.previous();
            if (!(message instanceof ToolExecutionResultMessage tool)
                    || !LINK_TOOL.equals(tool.toolName())) {
                continue;
            }
            Matcher matcher = URL_PATTERN.matcher(tool.text());
            if (matcher.find()) return Optional.of(trimPunctuation(matcher.group()));
        }
        return Optional.empty();
    }

    private static Map<String, Object> parseArguments(String json) {
        try {
            return OBJECT_MAPPER.readValue(json, new TypeReference<>() { });
        } catch (Exception ignored) {
            return Map.of();
        }
    }

    private static boolean copy(
            Map<String, Object> source, Map<String, Object> target,
            String targetName, String alternateName) {
        Object value = source.getOrDefault(targetName, source.get(alternateName));
        if (value == null || value.toString().isBlank()) return false;
        target.put(targetName, value.toString());
        return true;
    }

    private static boolean executed(AgentState state, String toolName) {
        return state.executedToolSignatures().stream()
                .anyMatch(signature -> signature.startsWith(toolName + ":"));
    }

    private static String trimPunctuation(String link) {
        return link.replaceAll("[),.;，。；）】]+$", "");
    }
}

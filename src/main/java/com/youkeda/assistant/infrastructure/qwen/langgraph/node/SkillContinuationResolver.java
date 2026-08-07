package com.youkeda.assistant.infrastructure.qwen.langgraph.node;

import com.youkeda.assistant.platform.skill.Skill;
import com.youkeda.assistant.platform.skill.SkillRegistry;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/** 根据紧邻上一轮的工具调用解析“1”“继续”等简短续接回复。 */
@Component
public final class SkillContinuationResolver {
    private static final Pattern SHORT_REPLY = Pattern.compile(
            "^(?:[1-9]|第?[一二三四五六七八九](?:个|项)?|继续|好的?|确认)$");

    private final SkillRegistry registry;

    public SkillContinuationResolver(SkillRegistry registry) {
        this.registry = registry;
    }

    public Optional<Skill> resolve(String query, List<ChatMessage> history) {
        String normalized = query == null ? "" : query.strip();
        if (!SHORT_REPLY.matcher(normalized).matches()) return Optional.empty();
        Set<String> previousTools = previousTurnTools(history);
        if (previousTools.isEmpty()) return Optional.empty();
        return registry.enabled().stream()
                .filter(skill -> skill.getBoundTools().stream().anyMatch(previousTools::contains))
                .min(java.util.Comparator.comparingInt(Skill::getPriority)
                        .thenComparing(Skill::id));
    }

    private static Set<String> previousTurnTools(List<ChatMessage> history) {
        Set<String> tools = new LinkedHashSet<>();
        boolean currentUserSeen = false;
        for (int index = history.size() - 1; index >= 0; index--) {
            ChatMessage message = history.get(index);
            if (message instanceof UserMessage) {
                if (currentUserSeen) break;
                currentUserSeen = true;
                continue;
            }
            if (!currentUserSeen) continue;
            if (message instanceof ToolExecutionResultMessage result) {
                tools.add(result.toolName());
            } else if (message instanceof AiMessage ai && ai.hasToolExecutionRequests()) {
                ai.toolExecutionRequests().forEach(call -> tools.add(call.name()));
            }
        }
        return Set.copyOf(tools);
    }
}

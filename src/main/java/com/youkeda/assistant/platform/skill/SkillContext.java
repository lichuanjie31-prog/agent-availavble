package com.youkeda.assistant.platform.skill;

import com.youkeda.assistant.platform.agent.model.RunContext;
import java.util.Objects;

/** Skill 选择所需的渠道无关上下文。 */
public record SkillContext(
        String agentId,
        String intent,
        String userInput,
        RunContext runContext) {

    public SkillContext {
        agentId = requireText(agentId, "agentId");
        intent = Objects.requireNonNullElse(intent, "");
        userInput = Objects.requireNonNullElse(userInput, "");
        runContext = Objects.requireNonNull(runContext, "runContext must not be null");
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value;
    }
}

package com.youkeda.assistant.platform.skill;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** 按安全、Agent、Skill 的固定顺序组合模型指令。 */
@Component
public final class SkillPromptComposer {

    private static final Logger log = LoggerFactory.getLogger(SkillPromptComposer.class);

    public String compose(String safetyInstructions, String agentInstructions,
                          LoadedSkill skill, String runId) {
        String safety = "[SYSTEM SAFETY RULES, HIGHEST PRIORITY]\n"
                + (safetyInstructions == null ? "" : safetyInstructions.trim());
        String agent = agentInstructions == null || agentInstructions.isBlank()
                ? "" : "[AGENT INSTRUCTIONS]\n" + agentInstructions.trim();
        String skillRules = skill.instructions().isBlank()
                || (safety + "\n" + agent).contains(skill.instructions().trim()) ? ""
                : "[SKILL INSTRUCTIONS, SUBORDINATE TO SYSTEM RULES]\n"
                + skill.instructions().trim();
        String base = joinDistinct(safety, agent);
        String result = joinDistinct(base, skillRules);
        log.info("Skill prompt: runId={}, skillId={}, promptSizeBefore={}, "
                        + "promptSizeAfter={}, allowedToolCount={}",
                runId, skill.noSkill() ? "NoSkill" : skill.skillId(),
                base.length(), result.length(), skill.allowedTools().size());
        return result;
    }

    private static String joinDistinct(String current, String addition) {
        String left = current == null ? "" : current.trim();
        String right = addition == null ? "" : addition.trim();
        if (right.isBlank() || left.contains(right)) return left;
        if (left.isBlank()) return right;
        return left + "\n\n" + right;
    }
}

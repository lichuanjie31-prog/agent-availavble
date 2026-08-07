package com.youkeda.assistant.platform.skill;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** 使用 Agent 范围、意图和关键词进行本地确定性选择。 */
@Component
public final class DefaultSkillSelector implements SkillSelector {

    private static final Logger log = LoggerFactory.getLogger(DefaultSkillSelector.class);
    private final SkillRegistry registry;

    public DefaultSkillSelector(SkillRegistry registry) { this.registry = registry; }

    @Override
    public SkillMatch select(SkillContext context) {
        long startedAt = System.nanoTime();
        List<Skill> candidates = registry.enabled().stream()
                .filter(skill -> skill.supportedAgentIds().contains(context.agentId()))
                .toList();
        List<Skill> matches = candidates.stream()
                .filter(skill -> matchesIntent(skill, context) || skill.supports(context))
                .sorted(Comparator.comparingInt((Skill skill) -> skill.policy().priority())
                        .thenComparing(Skill::id))
                .toList();
        SkillMatch result = matches.isEmpty()
                ? SkillMatch.noSkill(candidates.size())
                : new SkillMatch(java.util.Optional.of(matches.get(0)),
                        matchesIntent(matches.get(0), context) ? "intent" : "local-rule",
                        candidates.size());
        log.info("Skill selection: runId={}, agentId={}, intent='{}', "
                        + "candidateSkillCount={}, candidateIds={}, "
                        + "matchCount={}, selectedSkillId={}, selectionReason={}, "
                        + "selectionDurationMs={}",
                context.runContext().runId(), context.agentId(), context.intent(),
                candidates.size(),
                candidates.stream().map(Skill::id).collect(Collectors.joining(",")),
                matches.size(),
                result.skill().map(Skill::id).orElse("NoSkill"), result.reason(),
                (System.nanoTime() - startedAt) / 1_000_000);
        return result;
    }

    private static boolean matchesIntent(Skill skill, SkillContext context) {
        boolean matches = !context.intent().isBlank()
                && skill.id().equalsIgnoreCase(context.intent());
        if (!matches) {
            log.debug("Skill '{}' 与意图 '{}' 不匹配", skill.id(), context.intent());
        }
        return matches;
    }
}

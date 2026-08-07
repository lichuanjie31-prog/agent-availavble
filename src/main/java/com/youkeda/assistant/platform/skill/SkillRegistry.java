package com.youkeda.assistant.platform.skill;

import com.youkeda.assistant.platform.tool.ToolRegistry;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** 注册 Skill，校验重复 id 和不存在的 Tool 引用。 */
@Component
public final class SkillRegistry {

    private final Map<String, Skill> skills;

    public SkillRegistry(List<Skill> discoveredSkills, ToolRegistry toolRegistry) {
        Map<String, Skill> registered = new LinkedHashMap<>();
        for (Skill skill : discoveredSkills) {
            Skill previous = registered.putIfAbsent(skill.id(), skill);
            if (previous != null) {
                throw new IllegalStateException("Duplicate Skill id: " + skill.id());
            }
            for (String toolName : skill.allowedTools()) {
                if (toolRegistry.find(toolName).isEmpty()) {
                    throw new IllegalStateException(
                            "Skill '" + skill.id() + "' references unknown Tool: " + toolName);
                }
            }
        }
        skills = Map.copyOf(registered);
    }

    public Optional<Skill> find(String id) { return Optional.ofNullable(skills.get(id)); }

    public Collection<Skill> all() { return skills.values(); }

    public Collection<Skill> enabled() {
        return skills.values().stream().filter(Skill::isEnabled).toList();
    }
}

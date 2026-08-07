package com.youkeda.assistant.platform.skill;

import com.youkeda.assistant.platform.tool.runtime.ToolAvailabilityPolicy;
import com.youkeda.assistant.platform.tool.runtime.ToolCatalog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** 管理 Skill 的启动校验和输入前确定性选择。 */
@Component
public class SkillManager {

    private static final Logger log = LoggerFactory.getLogger(SkillManager.class);

    private final Map<String, Skill> skillMap;
    private final Map<String, List<Skill>> toolToSkills;
    private final Set<String> safeDefaultTools;

    public SkillManager(
            List<Skill> skills,
            ToolCatalog toolCatalog,
            ToolAvailabilityPolicy availabilityPolicy) {
        safeDefaultTools = availabilityPolicy.enabledToolNames();
        Map<String, Skill> loaded = new LinkedHashMap<>();
        Map<String, List<Skill>> bindings = new LinkedHashMap<>();
        for (Skill skill : skills) {
            if (!skill.isEnabled()) {
                continue;
            }
            Skill previous = loaded.putIfAbsent(skill.getName(), skill);
            if (previous != null) {
                log.warn("发现重复 Skill 名称 '{}': {} 与 {}，后者不参与选择",
                        skill.getName(), previous.getClass().getName(), skill.getClass().getName());
                continue;
            }
            for (String tool : skill.getBoundTools()) {
                if (!toolCatalog.bindings().containsKey(tool)) {
                    log.warn("Skill '{}' 绑定了不存在的 Tool: {}", skill.getName(), tool);
                }
                bindings.computeIfAbsent(tool, ignored -> new ArrayList<>()).add(skill);
            }
        }
        bindings.forEach((tool, boundSkills) -> {
            if (boundSkills.size() > 1) {
                log.warn("Tool '{}' 同时绑定多个 Skill: {}", tool,
                        boundSkills.stream().map(Skill::getName).toList());
            }
        });
        skillMap = Map.copyOf(loaded);
        toolToSkills = bindings.entrySet().stream().collect(Collectors.toUnmodifiableMap(
                Map.Entry::getKey, entry -> List.copyOf(entry.getValue())));
        log.info("加载 {} 个启用 Skill，绑定 {} 个 Tool", skillMap.size(), toolToSkills.size());
    }

    public SkillSelection selectForInput(String input) {
        List<Skill> selected = skillMap.values().stream()
                .filter(skill -> skill.supports(input))
                .sorted(Comparator.comparingInt(Skill::getPriority).thenComparing(Skill::getName))
                .toList();
        if (selected.isEmpty()) {
            return new SkillSelection(List.of(), safeDefaultTools, "");
        }
        return selectionFrom(selected);
    }

    public SkillSelection selectionForNames(Collection<String> names) {
        if (names == null || names.isEmpty()) {
            return new SkillSelection(List.of(), safeDefaultTools, "");
        }
        List<Skill> selected = names.stream().map(skillMap::get)
                .filter(Objects::nonNull)
                .sorted(Comparator.comparingInt(Skill::getPriority).thenComparing(Skill::getName))
                .toList();
        return selected.isEmpty()
                ? new SkillSelection(List.of(), safeDefaultTools, "") : selectionFrom(selected);
    }

    private SkillSelection selectionFrom(List<Skill> selected) {
        LinkedHashSet<String> tools = new LinkedHashSet<>();
        LinkedHashSet<String> prompts = new LinkedHashSet<>();
        for (Skill skill : selected) {
            tools.addAll(skill.getBoundTools());
            String prompt = skill.getPromptSegment();
            if (prompt != null && !prompt.isBlank()) {
                prompts.add(prompt);
            }
        }
        return new SkillSelection(selected.stream().map(Skill::getName).toList(),
                tools, String.join("\n\n", prompts));
    }

    public Collection<Skill> getAllSkills() {
        return skillMap.values();
    }

    public Skill getSkill(String name) {
        return skillMap.get(name);
    }

    public Skill getSkillForTool(String toolName) {
        return toolToSkills.getOrDefault(toolName, List.of()).stream().findFirst().orElse(null);
    }

    public Set<String> getAllBoundTools() {
        return toolToSkills.keySet();
    }

    public boolean hasSkillForTool(String toolName) {
        return toolToSkills.containsKey(toolName);
    }

    public Map<String, Object> getStatistics() {
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalSkills", skillMap.size());
        stats.put("totalBoundTools", toolToSkills.size());
        stats.put("skills", skillMap.values().stream().map(skill -> Map.of(
                "name", skill.getName(), "description", skill.getDescription(),
                "toolCount", skill.getBoundTools().size(), "priority", skill.getPriority()))
                .toList());
        return stats;
    }
}

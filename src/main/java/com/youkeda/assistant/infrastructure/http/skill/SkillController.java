package com.youkeda.assistant.infrastructure.http.skill;

import com.youkeda.assistant.platform.skill.Skill;
import com.youkeda.assistant.platform.skill.SkillManager;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * Skill 管理 API
 */
@RestController
@RequestMapping("/api/skills")
public class SkillController {

    private final SkillManager skillManager;

    public SkillController(SkillManager skillManager) {
        this.skillManager = skillManager;
    }

    /**
     * 获取所有 Skill
     */
    @GetMapping
    public List<Map<String, Object>> getAllSkills() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Skill skill : skillManager.getAllSkills()) {
            Map<String, Object> info = new LinkedHashMap<>();
            info.put("name", skill.getName());
            info.put("description", skill.getDescription());
            info.put("priority", skill.getPriority());
            info.put("enabled", skill.isEnabled());
            info.put("boundTools", skill.getBoundTools());
            result.add(info);
        }
        return result;
    }

    /**
     * 获取指定 Skill
     */
    @GetMapping("/{name}")
    public Map<String, Object> getSkill(@PathVariable String name) {
        Skill skill = skillManager.getSkill(name);
        if (skill == null) {
            return Map.of("error", "Skill not found: " + name);
        }

        Map<String, Object> info = new LinkedHashMap<>();
        info.put("name", skill.getName());
        info.put("description", skill.getDescription());
        info.put("priority", skill.getPriority());
        info.put("enabled", skill.isEnabled());
        info.put("boundTools", skill.getBoundTools());
        return info;
    }

    /**
     * 获取工具对应的 Skill
     */
    @GetMapping("/tool/{toolName}")
    public Map<String, Object> getSkillForTool(@PathVariable String toolName) {
        Skill skill = skillManager.getSkillForTool(toolName);
        if (skill == null) {
            return Map.of(
                    "toolName", toolName,
                    "hasSkill", false,
                    "message", "No skill bound to this tool"
            );
        }

        Map<String, Object> info = new LinkedHashMap<>();
        info.put("toolName", toolName);
        info.put("hasSkill", true);
        info.put("skillName", skill.getName());
        info.put("skillDescription", skill.getDescription());
        return info;
    }

    /**
     * 获取 Skill 统计信息
     */
    @GetMapping("/stats")
    public Map<String, Object> getStatistics() {
        return skillManager.getStatistics();
    }

    /**
     * 获取所有已绑定的工具
     */
    @GetMapping("/tools")
    public Set<String> getAllBoundTools() {
        return skillManager.getAllBoundTools();
    }
}

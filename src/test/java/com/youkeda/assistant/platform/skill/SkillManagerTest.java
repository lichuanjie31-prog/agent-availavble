package com.youkeda.assistant.platform.skill;

import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import com.youkeda.assistant.platform.tool.runtime.AgentToolProperties;
import com.youkeda.assistant.platform.tool.runtime.ToolAvailabilityPolicy;
import com.youkeda.assistant.platform.tool.runtime.ToolCatalog;
import dev.langchain4j.agent.tool.Tool;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticApplicationContext;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkillManagerTest {

    @Test
    void selectsEnabledSkillsByPriorityAndDeduplicatesToolsAndPrompts() {
        SkillManager manager = managerWith(
                skill("late", 20, List.of("searchWeb"), "搜索", "shared"),
                skill("early", 10, List.of("calculateExpression", "searchWeb"), "搜索", "shared"),
                disabledSkill());

        SkillSelection selection = manager.selectForInput("请帮我搜索资料");

        assertEquals(List.of("early", "late"), selection.skillNames());
        assertEquals(Set.of("calculateExpression", "searchWeb"), selection.allowedToolNames());
        assertEquals("shared", selection.promptSegment());
        assertFalse(selection.skillNames().contains("disabled"));
    }

    @Test
    void usesSafeGlobalDefaultWhenNoSkillMatches() {
        SkillManager manager = managerWith(skill("calculation", 10,
                List.of("calculateExpression"), "计算", "rule"));

        SkillSelection selection = manager.selectForInput("你好");

        assertTrue(selection.skillNames().isEmpty());
        assertEquals(new ToolAvailabilityPolicy(new AgentToolProperties()).enabledToolNames(),
                selection.allowedToolNames());
        assertTrue(selection.promptSegment().isEmpty());
    }

    private static SkillManager managerWith(Skill... skills) {
        StaticApplicationContext context = new StaticApplicationContext();
        context.getBeanFactory().registerSingleton("tools", new CoreTools());
        context.refresh();
        ToolCatalog catalog = new ToolCatalog();
        catalog.setApplicationContext(context);
        return new SkillManager(List.of(skills), catalog,
                new ToolAvailabilityPolicy(new AgentToolProperties()));
    }

    private static Skill skill(String name, int priority, List<String> tools,
                               String keyword, String prompt) {
        return new Skill() {
            @Override public String getName() { return name; }
            @Override public String getDescription() { return name; }
            @Override public List<String> getBoundTools() { return tools; }
            @Override public String getPromptSegment() { return prompt; }
            @Override public List<String> getTriggerKeywords() { return List.of(keyword); }
            @Override public int getPriority() { return priority; }
        };
    }

    private static Skill disabledSkill() {
        return new Skill() {
            @Override public String getName() { return "disabled"; }
            @Override public String getDescription() { return "disabled"; }
            @Override public List<String> getBoundTools() { return List.of("searchWeb"); }
            @Override public String getPromptSegment() { return "disabled"; }
            @Override public List<String> getTriggerKeywords() { return List.of("搜索"); }
            @Override public boolean isEnabled() { return false; }
        };
    }

    @ToolBean
    static final class CoreTools {
        @Tool("calculate") public String calculateExpression() { return ""; }
        @Tool("search") public String searchWeb() { return ""; }
    }
}

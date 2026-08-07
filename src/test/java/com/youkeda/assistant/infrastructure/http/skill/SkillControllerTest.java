package com.youkeda.assistant.infrastructure.http.skill;

import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import com.youkeda.assistant.platform.skill.Skill;
import com.youkeda.assistant.platform.skill.SkillManager;
import com.youkeda.assistant.platform.tool.runtime.AgentToolProperties;
import com.youkeda.assistant.platform.tool.runtime.ToolAvailabilityPolicy;
import com.youkeda.assistant.platform.tool.runtime.ToolCatalog;
import dev.langchain4j.agent.tool.Tool;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticApplicationContext;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;

class SkillControllerTest {

    @Test
    void doesNotExposePromptSegment() {
        SkillController controller = new SkillController(manager());

        Map<String, Object> result = controller.getSkill("calculation");

        assertFalse(result.containsKey("promptSegment"));
    }

    private static SkillManager manager() {
        StaticApplicationContext context = new StaticApplicationContext();
        context.getBeanFactory().registerSingleton("tools", new CoreTools());
        context.refresh();
        ToolCatalog catalog = new ToolCatalog();
        catalog.setApplicationContext(context);
        Skill skill = new Skill() {
            @Override public String getName() { return "calculation"; }
            @Override public String getDescription() { return "calculation"; }
            @Override public List<String> getBoundTools() { return List.of("calculateExpression"); }
            @Override public String getPromptSegment() { return "internal prompt"; }
        };
        return new SkillManager(List.of(skill), catalog,
                new ToolAvailabilityPolicy(new AgentToolProperties()));
    }

    @ToolBean
    static final class CoreTools {
        @Tool("calculate")
        public String calculateExpression() { return ""; }
    }
}

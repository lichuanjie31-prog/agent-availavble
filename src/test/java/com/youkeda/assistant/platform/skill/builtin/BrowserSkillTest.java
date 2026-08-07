package com.youkeda.assistant.platform.skill.builtin;

import com.youkeda.assistant.platform.agent.model.RunContext;
import com.youkeda.assistant.platform.skill.DefaultSkillSelector;
import com.youkeda.assistant.platform.skill.Skill;
import com.youkeda.assistant.platform.skill.SkillContext;
import com.youkeda.assistant.platform.skill.SkillRegistry;
import com.youkeda.assistant.platform.tool.ToolDescriptor;
import com.youkeda.assistant.platform.tool.ToolRegistry;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BrowserSkillTest {
    private static final Set<String> BROWSER_TOOLS = Set.of(
            "browserOpen", "browserClickText", "browserFill",
            "browserReadPage", "browserGoBack", "browserClose");

    private final BrowserSkill skill = new BrowserSkill();

    @Test
    void recognizesBrowserRequestsAndExposesCompleteWorkflow() {
        assertTrue(skill.supports("帮我打开浏览器"));
        assertTrue(skill.supports("用浏览器打开 https://example.com"));
        assertTrue(skill.supports("帮我打开百度网站"));
        assertTrue(skill.supports("https://baidu.com"));
        assertTrue(skill.supports("点击坚定不移推动高质量发展"));
        assertTrue(skill.supports("点击页面里的登录按钮"));
        assertTrue(skill.supports("查看当前网页内容"));
        assertTrue(skill.supports("在搜索框输入 Java"));
        assertTrue(skill.supports("在搜索输入抖音"));
        assertTrue(skill.supports("浏览器后退"));
        assertTrue(skill.supports("关闭当前网页"));
        assertTrue(skill.supports("验证完成，请继续"));
        assertTrue(skill.supports("刷新页面"));
        assertTrue(skill.supports("登录处理完成，请继续"));
        assertFalse(skill.supports("帮我计算 1 加 1"));
        assertEquals(BROWSER_TOOLS, Set.copyOf(skill.getBoundTools()));
    }

    @Test
    void selectorRoutesDirectClickRequestToBrowserSkill() {
        SkillRegistry registry = new SkillRegistry(List.of(skill), toolRegistry());
        DefaultSkillSelector selector = new DefaultSkillSelector(registry);
        SkillContext context = new SkillContext("chat-agent", "", "点击坚定不移推动高质量发展",
                new RunContext("run-click", "correlation-click", Instant.now(), Map.of()));

        assertEquals("browser", selector.select(context).skill().orElseThrow().id());
    }

    @Test
    void selectorRoutesCurrentPageInspectionToReadToolSkill() {
        SkillRegistry registry = new SkillRegistry(List.of(skill), toolRegistry());
        DefaultSkillSelector selector = new DefaultSkillSelector(registry);
        SkillContext context = new SkillContext("chat-agent", "", "查看当前网页内容",
                new RunContext("run-read", "correlation-read", Instant.now(), Map.of()));

        assertEquals("browser", selector.select(context).skill().orElseThrow().id());
    }

    @Test
    void selectorRoutesSearchFieldInputToBrowserSkillAheadOfWebSearch() {
        Skill webSearch = new Skill() {
            @Override
            public String getName() {
                return "web-search";
            }

            @Override
            public String getDescription() {
                return "互联网搜索";
            }

            @Override
            public List<String> getBoundTools() {
                return List.of();
            }

            @Override
            public List<String> getTriggerKeywords() {
                return List.of("搜索");
            }

            @Override
            public String getPromptSegment() {
                return "";
            }

            @Override
            public int getPriority() {
                return 70;
            }
        };
        SkillRegistry registry = new SkillRegistry(List.of(skill, webSearch), toolRegistry());
        DefaultSkillSelector selector = new DefaultSkillSelector(registry);
        SkillContext context = new SkillContext("chat-agent", "", "在搜索输入抖音",
                new RunContext("run-fill", "correlation-fill", Instant.now(), Map.of()));

        assertEquals("browser", selector.select(context).skill().orElseThrow().id());
    }

    @Test
    void selectorRoutesOpenBrowserRequestToBrowserSkill() {
        SkillRegistry registry = new SkillRegistry(List.of(skill), toolRegistry());
        DefaultSkillSelector selector = new DefaultSkillSelector(registry);
        SkillContext context = new SkillContext("chat-agent", "", "帮我打开浏览器",
                new RunContext("run-1", "correlation-1", Instant.now(), Map.of()));

        assertEquals("browser", selector.select(context).skill().orElseThrow().id());
    }

    private static ToolRegistry toolRegistry() {
        Map<String, ToolDescriptor> descriptors = BROWSER_TOOLS.stream()
                .collect(java.util.stream.Collectors.toMap(name -> name,
                        name -> new ToolDescriptor(
                                name, name, "chat", "browser", false, true)));
        return new ToolRegistry() {
            @Override
            public Collection<ToolDescriptor> all() {
                return descriptors.values();
            }

            @Override
            public Optional<ToolDescriptor> find(String name) {
                return Optional.ofNullable(descriptors.get(name));
            }
        };
    }
}

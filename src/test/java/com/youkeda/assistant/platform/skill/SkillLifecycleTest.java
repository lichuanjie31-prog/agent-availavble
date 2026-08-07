package com.youkeda.assistant.platform.skill;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.platform.tool.runtime.AgentToolAllowlistCatalog;
import com.youkeda.assistant.platform.tool.runtime.DefaultToolPolicy;
import com.youkeda.assistant.platform.tool.runtime.DefaultToolSelector;
import com.youkeda.assistant.platform.agent.model.RunContext;
import com.youkeda.assistant.platform.tool.ToolDescriptor;
import com.youkeda.assistant.platform.tool.ToolRegistry;
import com.youkeda.assistant.platform.tool.ToolSelectionContext;
import com.youkeda.assistant.platform.skill.builtin.InfoQuerySkill;
import com.youkeda.assistant.platform.skill.builtin.KnowledgeSearchSkill;
import com.youkeda.assistant.platform.skill.builtin.StudyCoachSkill;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class SkillLifecycleTest {

    @Test
    void builtinSkillsRouteWeatherKnowledgeAndLearningDeterministically() {
        SkillRegistry registry = new SkillRegistry(List.of(
                new InfoQuerySkill(), new KnowledgeSearchSkill(), new StudyCoachSkill()),
                registry("searchNews", "getWeather", "getOilPrice", "getExchangeRate",
                        "searchKnowledge", "studyCoach"));
        DefaultSkillSelector selector = new DefaultSkillSelector(registry);

        assertEquals("info-query", selector.select(
                context("chat-agent", "", "杭州明天天气如何"))
                .skill().orElseThrow().id());
        assertEquals("knowledge-search", selector.select(
                context("chat-agent", "", "上传的专业规划文件讲了什么"))
                .skill().orElseThrow().id());
        assertEquals("study-coach", selector.select(
                context("learning-agent", "", "帮我制定复习计划"))
                .skill().orElseThrow().id());
    }

    @Test
    void rejectsDuplicateSkillIdsAndUnknownToolReferences() {
        ToolRegistry tools = registry("calculateExpression");
        assertThrows(IllegalStateException.class, () -> new SkillRegistry(
                List.of(skill("same", "chat-agent", true, 1, Set.of(), "x"),
                        skill("same", "chat-agent", true, 2, Set.of(), "x")), tools));
        assertThrows(IllegalStateException.class, () -> new SkillRegistry(
                List.of(skill("bad", "chat-agent", true, 1,
                        Set.of("missingTool"), "x")), tools));
    }

    @Test
    void selectsOnlyEnabledSkillForCurrentAgent() {
        SkillRegistry registry = new SkillRegistry(List.of(
                skill("learning", "learning-agent", true, 2,
                        Set.of("searchKnowledge"), "learn"),
                skill("housing", "housing-agent", true, 1,
                        Set.of("planTransitRoute"), "house"),
                skill("disabled", "learning-agent", false, 0,
                        Set.of("searchKnowledge"), "learn")),
                registry("searchKnowledge", "planTransitRoute"));
        DefaultSkillSelector selector = new DefaultSkillSelector(registry);

        SkillMatch learning = selector.select(context("learning-agent", "learning", "learn"));
        SkillMatch housing = selector.select(context("housing-agent", "learning", "learn"));

        assertEquals("learning", learning.skill().orElseThrow().id());
        assertTrue(housing.skill().isEmpty());
    }

    @Test
    void resolvesEqualPriorityMatchesDeterministicallyById() {
        SkillRegistry registry = new SkillRegistry(List.of(
                skill("zeta", "chat-agent", true, 10, Set.of(), "match"),
                skill("alpha", "chat-agent", true, 10, Set.of(), "match")), registry());

        SkillMatch match = new DefaultSkillSelector(registry)
                .select(context("chat-agent", "", "match"));

        assertEquals("alpha", match.skill().orElseThrow().id());
    }

    @Test
    void noSkillLoadsMinimalSafeToolsAndEmptySkillAllowsNoTools() {
        SkillLoader loader = new SkillLoader(new AgentToolAllowlistCatalog());
        LoadedSkill noSkill = loader.load(SkillMatch.noSkill(0),
                context("chat-agent", "", "hello"));
        Skill empty = skill("empty", "chat-agent", true, 1, Set.of(), "empty");
        LoadedSkill loadedEmpty = loader.load(
                new SkillMatch(Optional.of(empty), "local-rule", 1),
                context("chat-agent", "", "empty"));

        assertEquals(Set.of("calculateExpression", "getCurrentDateTime"),
                noSkill.allowedTools());
        assertTrue(loadedEmpty.allowedTools().isEmpty());
    }

    @Test
    void skillToolsIntersectAgentAllowlistAndEmptySetDoesNotOpenTools() {
        ToolRegistry tools = registry("calculateExpression", "getWeather", "searchWeb");
        DefaultToolSelector selector = new DefaultToolSelector(
                tools, new DefaultToolPolicy(new AgentToolAllowlistCatalog()),
                new AgentToolAllowlistCatalog());

        var selected = selector.select(toolContext("chat-agent", "weather-skill",
                Set.of("getWeather", "outsideAgent")));
        var empty = selector.select(toolContext("chat-agent", "empty-skill", Set.of()));

        assertEquals(List.of("getWeather"), selected.stream().map(ToolDescriptor::name).toList());
        assertTrue(empty.isEmpty());
    }

    @Test
    void promptKeepsSafetyFirstAndDoesNotDuplicateSkillInstructions() {
        LoadedSkill loaded = new LoadedSkill("skill", "skill-rule", Set.of(),
                Optional.empty(), new SkillPolicy(false, false, 1), Optional.empty(), false);
        String prompt = new SkillPromptComposer().compose(
                "safety-rule", "agent-rule skill-rule", loaded, "run-1");

        assertTrue(prompt.indexOf("safety-rule") < prompt.indexOf("agent-rule"));
        assertEquals(prompt.indexOf("skill-rule"), prompt.lastIndexOf("skill-rule"));
        assertTrue(prompt.contains("HIGHEST PRIORITY"));
    }

    @Test
    void confirmationProducesPendingApproval() {
        Skill sensitive = skill("sensitive", "chat-agent", true, 1,
                Set.of("launch"), "open", new SkillPolicy(true, true, 1));
        LoadedSkill loaded = new SkillLoader(new AgentToolAllowlistCatalog()).load(
                new SkillMatch(Optional.of(sensitive), "intent", 1),
                context("chat-agent", "sensitive", "open"));

        assertTrue(loaded.pendingApproval().isPresent());
        assertEquals(Set.of("launch"), loaded.pendingApproval().orElseThrow().sensitiveToolNames());
    }

    @Test
    void outputValidationRepairsAtMostOnce() {
        SkillOutputValidator validator = new SkillOutputValidator(new ObjectMapper());
        AtomicInteger attempts = new AtomicInteger();
        String schema = "{\"type\":\"object\",\"required\":[\"ok\"]}";
        var repaired = validator.validate("{\"other\":true}", Optional.of(schema), value -> {
            attempts.incrementAndGet();
            return "{\"ok\":true}";
        });
        var failed = validator.validate("invalid", Optional.of(schema), value -> {
            attempts.incrementAndGet();
            return "still invalid";
        });

        assertTrue(repaired.valid());
        assertFalse(failed.valid());
        assertEquals(2, attempts.get());
    }

    private static Skill skill(String id, String agentId, boolean enabled, int priority,
                               Set<String> tools, String keyword) {
        return skill(id, agentId, enabled, priority, tools, keyword,
                new SkillPolicy(false, false, priority));
    }

    private static Skill skill(String id, String agentId, boolean enabled, int priority,
                               Set<String> tools, String keyword, SkillPolicy policy) {
        return new Skill() {
            @Override public String getName() { return id; }
            @Override public String getDescription() { return id; }
            @Override public List<String> getBoundTools() { return List.copyOf(tools); }
            @Override public String getPromptSegment() { return id + "-instructions"; }
            @Override public List<String> getTriggerKeywords() { return List.of(keyword); }
            @Override public int getPriority() { return priority; }
            @Override public boolean isEnabled() { return enabled; }
            @Override public Set<String> supportedAgentIds() { return Set.of(agentId); }
            @Override public SkillPolicy policy() { return policy; }
        };
    }

    private static SkillContext context(String agentId, String intent, String input) {
        return new SkillContext(agentId, intent, input,
                new RunContext("run-1", "correlation-1", Instant.now(),
                        Map.of("lastToolNames", List.of("ignored"))));
    }

    private static ToolSelectionContext toolContext(
            String agentId, String skillId, Set<String> requested) {
        return new ToolSelectionContext(agentId, "", skillId,
                new RunContext("run-1", "correlation-1", Instant.now(), Map.of()),
                requested, Set.of());
    }

    private static ToolRegistry registry(String... names) {
        Map<String, ToolDescriptor> descriptors = java.util.Arrays.stream(names)
                .collect(java.util.stream.Collectors.toMap(name -> name,
                        name -> new ToolDescriptor(name, name, "test", "test", false, true)));
        return new ToolRegistry() {
            @Override public Collection<ToolDescriptor> all() { return descriptors.values(); }
            @Override public Optional<ToolDescriptor> find(String name) {
                return Optional.ofNullable(descriptors.get(name));
            }
        };
    }
}

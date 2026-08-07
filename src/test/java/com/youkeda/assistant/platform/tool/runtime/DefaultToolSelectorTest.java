package com.youkeda.assistant.platform.tool.runtime;

import com.youkeda.assistant.platform.agent.model.RunContext;
import com.youkeda.assistant.platform.tool.ToolDescriptor;
import com.youkeda.assistant.platform.tool.ToolRegistry;
import com.youkeda.assistant.platform.tool.ToolSelectionContext;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DefaultToolSelectorTest {

    @Test
    void chatAgentReceivesEveryAuthorizedToolExceptWorkflowOnlyTools() {
        Fixture fixture = fixture(Set.of());

        Set<String> selected = names(fixture.selector.select(
                context(AgentToolAllowlistCatalog.CHAT_AGENT)));

        assertEquals(fixture.catalog.allowedTools(
                AgentToolAllowlistCatalog.CHAT_AGENT), selected);
        assertEquals(57, selected.size());
        assertTrue(selected.contains("searchDidiPlace"));
        assertTrue(selected.contains("estimateDidiRide"));
        assertTrue(selected.contains("generateDidiRideAppLink"));
        assertTrue(selected.contains("submitLarkApproval"));
        assertTrue(selected.contains("getLarkApprovalDefinition"));
        assertTrue(selected.contains("connectNotion"));
        assertTrue(selected.contains("saveConversationNote"));
        assertTrue(selected.contains("searchLiepinJobs"));
        assertTrue(selected.contains("readLiepinJob"));
        assertFalse(selected.contains("scoreHousingCandidates"));
        assertFalse(selected.contains("searchAround"));
        assertFalse(selected.contains("planTransitRoute"));
        assertFalse(selected.contains("createBriefing"));
    }

    @Test
    void learningAndHousingToolsStayIsolated() {
        Fixture fixture = fixture(Set.of());

        Set<String> learning = names(fixture.selector.select(
                context(AgentToolAllowlistCatalog.LEARNING_AGENT)));
        Set<String> housing = names(fixture.selector.select(
                context(AgentToolAllowlistCatalog.HOUSING_AGENT)));

        assertFalse(learning.contains("scoreHousingCandidates"));
        assertFalse(learning.contains("searchAround"));
        assertFalse(housing.contains("studyCoach"));
        assertFalse(housing.contains("searchKnowledge"));
    }

    @Test
    void unknownAgentReceivesMinimalSafeTools() {
        Fixture fixture = fixture(Set.of());

        Set<String> selected = names(fixture.selector.select(
                context("missing-agent")));

        assertEquals(fixture.catalog.minimalSafeTools(), selected);
    }

    @Test
    void disabledToolCannotBeSelected() {
        Fixture fixture = fixture(Set.of("getWeather"));

        Set<String> selected = names(fixture.selector.select(
                context(AgentToolAllowlistCatalog.CHAT_AGENT)));

        assertFalse(selected.contains("getWeather"));
    }

    @Test
    void infoQueryOilPriceToolIsAvailableWhenTheSkillRequestsIt() {
        Fixture fixture = fixture(Set.of());
        ToolSelectionContext context = new ToolSelectionContext(
                AgentToolAllowlistCatalog.CHAT_AGENT, "general-chat", "info-query",
                new RunContext("run-oil", "correlation-oil", Instant.now(), Map.of()),
                Set.of("getOilPrice"), Set.of());

        assertEquals(Set.of("getOilPrice"), names(fixture.selector.select(context)));
    }

    @Test
    void everyConfiguredToolExistsInRegistry() {
        Fixture fixture = fixture(Set.of());

        assertTrue(fixture.catalog.all().values().stream()
                .flatMap(Collection::stream)
                .allMatch(name -> fixture.registry.find(name).isPresent()));
    }

    private static Fixture fixture(Set<String> disabled) {
        AgentToolAllowlistCatalog catalog = new AgentToolAllowlistCatalog();
        Map<String, ToolDescriptor> descriptors = new LinkedHashMap<>();
        catalog.all().values().stream().flatMap(Collection::stream).distinct()
                .forEach(name -> descriptors.put(name, descriptor(
                        name, !disabled.contains(name))));
        catalog.minimalSafeTools().forEach(name -> descriptors.putIfAbsent(
                name, descriptor(name, !disabled.contains(name))));
        ToolRegistry registry = new InMemoryRegistry(descriptors);
        DefaultToolPolicy policy = new DefaultToolPolicy(catalog);
        return new Fixture(catalog, registry,
                new DefaultToolSelector(registry, policy, catalog));
    }

    private static ToolDescriptor descriptor(String name, boolean enabled) {
        return new ToolDescriptor(name, name, "test", "test", false, enabled);
    }

    private static ToolSelectionContext context(String agentId) {
        return new ToolSelectionContext(agentId, "", "",
                new RunContext("run-1", "correlation-1", Instant.now(), Map.of()),
                Set.of(), Set.of());
    }

    private static Set<String> names(List<ToolDescriptor> descriptors) {
        return descriptors.stream().map(ToolDescriptor::name)
                .collect(java.util.stream.Collectors.toSet());
    }

    private record Fixture(
            AgentToolAllowlistCatalog catalog,
            ToolRegistry registry,
            DefaultToolSelector selector) {
    }

    private record InMemoryRegistry(Map<String, ToolDescriptor> descriptors)
            implements ToolRegistry {
        @Override public Collection<ToolDescriptor> all() { return descriptors.values(); }
        @Override public Optional<ToolDescriptor> find(String name) {
            return Optional.ofNullable(descriptors.get(name));
        }
    }
}

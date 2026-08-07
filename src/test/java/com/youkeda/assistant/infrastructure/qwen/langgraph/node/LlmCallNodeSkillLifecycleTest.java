package com.youkeda.assistant.infrastructure.qwen.langgraph.node;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.infrastructure.qwen.langgraph.AgentState;
import com.youkeda.assistant.infrastructure.persistence.memory.AgentMemoryManager;
import com.youkeda.assistant.platform.tool.provider.SmartToolProvider;
import com.youkeda.assistant.infrastructure.persistence.rag.service.RagContextService;
import com.youkeda.assistant.platform.skill.Skill;
import com.youkeda.assistant.platform.skill.SkillLoader;
import com.youkeda.assistant.platform.skill.SkillMatch;
import com.youkeda.assistant.platform.skill.SkillOutputValidator;
import com.youkeda.assistant.platform.skill.SkillPromptComposer;
import com.youkeda.assistant.platform.skill.SkillRegistry;
import com.youkeda.assistant.platform.skill.SkillSelector;
import com.youkeda.assistant.platform.tool.runtime.AgentToolAllowlistCatalog;
import com.youkeda.assistant.platform.tool.ToolDescriptor;
import com.youkeda.assistant.platform.tool.ToolRegistry;
import com.youkeda.assistant.platform.tool.ToolSelectionContext;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.output.Response;
import dev.langchain4j.service.tool.ToolProviderResult;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class LlmCallNodeSkillLifecycleTest {

    @Test
    void loadsSkillAndInjectsInstructionsBeforeFirstModelCall() {
        Skill skill = skill();
        SkillRegistry registry = new SkillRegistry(List.of(skill), toolRegistry());
        AtomicBoolean selected = new AtomicBoolean();
        SkillSelector selector = context -> {
            selected.set(true);
            return new SkillMatch(Optional.of(skill), "local-rule", 1);
        };
        ChatLanguageModel model = mock(ChatLanguageModel.class);
        AtomicReference<List<ChatMessage>> modelMessages = new AtomicReference<>();
        when(model.generate(any(List.class))).thenAnswer(invocation -> {
            assertTrue(selected.get());
            modelMessages.set(invocation.getArgument(0));
            return Response.from(AiMessage.from("done"));
        });
        SmartToolProvider provider = mock(SmartToolProvider.class);
        AtomicReference<ToolSelectionContext> toolContext = new AtomicReference<>();
        when(provider.provideTools(any(ToolSelectionContext.class))).thenAnswer(invocation -> {
            toolContext.set(invocation.getArgument(0));
            return new ToolProviderResult(Map.of());
        });
        AgentMemoryManager memory = mock(AgentMemoryManager.class);
        when(memory.relevantLongTermContext(any(), any())).thenReturn("");
        when(memory.getMessages(any())).thenReturn(List.of());
        RagContextService rag = mock(RagContextService.class);
        when(rag.retrieve(any(), any(), any(),
                org.mockito.ArgumentMatchers.anyBoolean())).thenReturn("");
        LlmCallNode node = new LlmCallNode(model, provider, memory, registry, selector,
                new SkillLoader(new AgentToolAllowlistCatalog()), new SkillPromptComposer(),
                new SkillOutputValidator(new ObjectMapper()), rag,
                new SkillContinuationResolver(registry));

        Map<String, Object> result = node.apply(new AgentState(Map.of(
                AgentState.USER_ID, "user-1",
                AgentState.TURN_ID, "run-1",
                AgentState.CURRENT_QUERY, "calculate 2+2",
                AgentState.LAST_TOOL_NAMES, List.of("searchWeb"),
                AgentState.ACTIVE_SKILL_NAMES, List.of(),
                AgentState.ALLOWED_TOOL_NAMES, Set.of())));

        String systemPrompt = modelMessages.get().stream()
                .filter(SystemMessage.class::isInstance)
                .map(SystemMessage.class::cast).findFirst().orElseThrow().text();
        assertTrue(systemPrompt.contains("calculation-instructions"));
        assertEquals("calculation", toolContext.get().skillId());
        assertEquals(Set.of("calculateExpression"), toolContext.get().requestedToolNames());
        assertEquals(List.of("calculation"), result.get(AgentState.ACTIVE_SKILL_NAMES));
    }

    private static Skill skill() {
        return new Skill() {
            @Override public String getName() { return "calculation"; }
            @Override public String getDescription() { return "calculation"; }
            @Override public List<String> getBoundTools() {
                return List.of("calculateExpression");
            }
            @Override public String getPromptSegment() {
                return "calculation-instructions";
            }
            @Override public List<String> getTriggerKeywords() { return List.of("calculate"); }
        };
    }

    private static ToolRegistry toolRegistry() {
        ToolDescriptor descriptor = new ToolDescriptor("calculateExpression", "calculate",
                "test", "test", false, true);
        return new ToolRegistry() {
            @Override public Collection<ToolDescriptor> all() { return List.of(descriptor); }
            @Override public Optional<ToolDescriptor> find(String name) {
                return descriptor.name().equals(name) ? Optional.of(descriptor) : Optional.empty();
            }
        };
    }
}

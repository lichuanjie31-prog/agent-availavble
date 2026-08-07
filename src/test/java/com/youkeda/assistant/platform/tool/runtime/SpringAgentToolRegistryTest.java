package com.youkeda.assistant.platform.tool.runtime;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import dev.langchain4j.agent.tool.Tool;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticApplicationContext;

class SpringAgentToolRegistryTest {

    @Test
    void rejectsDisabledAndUnknownToolsWithoutExecutingThem() {
        SpringAgentToolRegistry registry = registryWith(new SideEffectTools());
        AgentToolRegistry.ExecutionContext context =
                new AgentToolRegistry.ExecutionContext("user", "turn");

        AgentToolResult browser = registry.execute(
                new AgentToolCall("call-1", "browserOpen", "{}"), context);
        AgentToolResult launch = registry.execute(
                new AgentToolCall("call-2", "launch", "{}"), context);
        AgentToolResult document = registry.execute(
                new AgentToolCall("call-3", "createDocument", "{}"), context);
        AgentToolResult unknown = registry.execute(
                new AgentToolCall("call-4", "forgedTool", "{}"), context);

        assertFalse(browser.successful());
        assertTrue(browser.output().contains("未获授权"));
        assertFalse(launch.successful());
        assertFalse(document.successful());
        assertFalse(unknown.successful());
        assertTrue(unknown.output().contains("未知工具"));
    }

    @Test
    void rejectsToolOutsideCurrentSkillAllowlist() {
        SpringAgentToolRegistry registry = registryWith(new CoreTools());
        AgentToolResult result = registry.execute(
                new AgentToolCall("call-1", "searchWeb", "{}"),
                new AgentToolRegistry.ExecutionContext(
                        "conversation", "turn", java.util.Set.of("calculateExpression")));

        assertFalse(result.successful());
        assertTrue(result.output().contains("未获授权"));
    }

    private static SpringAgentToolRegistry registryWith(Object tool) {
        StaticApplicationContext context = new StaticApplicationContext();
        context.getBeanFactory().registerSingleton("tool", tool);
        context.refresh();
        ToolCatalog catalog = new ToolCatalog();
        catalog.setApplicationContext(context);
        AgentToolProperties properties = new AgentToolProperties();
        ToolAvailabilityPolicy availability = new ToolAvailabilityPolicy(properties);
        AgentToolAllowlistCatalog allowlists = new AgentToolAllowlistCatalog();
        SpringToolRegistryAdapter registry = new SpringToolRegistryAdapter(
                catalog, availability, new ToolMetadataCatalog());
        SpringToolExecutor executor = new SpringToolExecutor(
                catalog, registry, new DefaultToolPolicy(allowlists), properties);
        return new SpringAgentToolRegistry(registry, executor);
    }

    @ToolBean
    static final class SideEffectTools {
        @Tool("browser")
        public String browserOpen() {
            throw new AssertionError("disabled browser tool must not run");
        }

        @Tool("launch")
        public String launch() {
            throw new AssertionError("disabled launch tool must not run");
        }

        @Tool("document")
        public String createDocument() {
            throw new AssertionError("disabled document tool must not run");
        }
    }

    @ToolBean
    static final class CoreTools {
        @Tool("search")
        public String searchWeb() {
            throw new AssertionError("restricted tool must not run");
        }
    }
}

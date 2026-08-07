package com.youkeda.assistant.platform.tool.runtime;

import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import dev.langchain4j.agent.tool.Tool;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolCatalogTest {

    @Test
    void discoversDuplicateToolNames() {
        ToolCatalog catalog = catalogWith(new FirstDuplicateTool(), new SecondDuplicateTool());

        assertEquals(1, catalog.bindings().size());
        assertTrue(catalog.duplicateNames().contains("duplicateTool"));
    }

    @Test
    void registryAdapterRejectsDuplicateToolNames() {
        ToolCatalog catalog = catalogWith(
                new FirstDuplicateTool(), new SecondDuplicateTool());
        SpringToolRegistryAdapter registry = new SpringToolRegistryAdapter(
                catalog,
                new ToolAvailabilityPolicy(new AgentToolProperties()),
                new ToolMetadataCatalog());

        assertThrows(IllegalStateException.class, registry::all);
    }

    static ToolCatalog catalogWith(Object... tools) {
        StaticApplicationContext context = new StaticApplicationContext();
        for (int index = 0; index < tools.length; index++) {
            context.getBeanFactory().registerSingleton("tool" + index, tools[index]);
        }
        context.refresh();
        ToolCatalog catalog = new ToolCatalog();
        catalog.setApplicationContext(context);
        return catalog;
    }

    @ToolBean
    static final class FirstDuplicateTool {
        @Tool("first")
        public String duplicateTool() {
            return "first";
        }
    }

    @ToolBean
    static final class SecondDuplicateTool {
        @Tool("second")
        public String duplicateTool() {
            return "second";
        }
    }
}

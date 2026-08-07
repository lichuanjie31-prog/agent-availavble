package com.youkeda.assistant.platform.tool.provider;

import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import com.youkeda.assistant.platform.tool.runtime.AgentToolAllowlistCatalog;
import com.youkeda.assistant.platform.tool.runtime.AgentToolProperties;
import com.youkeda.assistant.platform.tool.runtime.DefaultToolPolicy;
import com.youkeda.assistant.platform.tool.runtime.DefaultToolSelector;
import com.youkeda.assistant.platform.tool.runtime.SpringToolRegistryAdapter;
import com.youkeda.assistant.platform.tool.runtime.ToolAvailabilityPolicy;
import com.youkeda.assistant.platform.tool.runtime.ToolCatalog;
import com.youkeda.assistant.platform.tool.runtime.ToolMetadataCatalog;
import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.service.tool.ToolProviderRequest;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticApplicationContext;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SmartToolProviderTest {

    @Test
    void exposesOnlyDefaultAllowlistedTools() {
        SmartToolProvider provider = providerWith(
                new CalculatorTool(), new WeatherTool(), new BrowserTool(),
                new LaunchTool(), new CreateDocumentTool());

        Set<String> names = provider.provideTools(
                        new ToolProviderRequest("", null))
                .tools().keySet().stream()
                .map(specification -> specification.name())
                .collect(java.util.stream.Collectors.toSet());

        assertEquals(Set.of("calculateExpression"), names);
    }

    @Test
    void intersectsSkillAllowlistWithGlobalAllowlist() {
        SmartToolProvider provider = providerWith(new CalculatorTool(), new WeatherTool(), new BrowserTool());

        Set<String> names = provider.provideTools(Set.of("calculateExpression", "browserOpen"))
                .tools().keySet().stream().map(specification -> specification.name())
                .collect(java.util.stream.Collectors.toSet());

        assertEquals(Set.of("calculateExpression"), names);
    }

    private static SmartToolProvider providerWith(Object... tools) {
        StaticApplicationContext context = new StaticApplicationContext();
        for (int index = 0; index < tools.length; index++) {
            context.getBeanFactory().registerSingleton("tool" + index, tools[index]);
        }
        context.refresh();
        ToolCatalog catalog = new ToolCatalog();
        catalog.setApplicationContext(context);
        ToolAvailabilityPolicy availability = new ToolAvailabilityPolicy(new AgentToolProperties());
        AgentToolAllowlistCatalog allowlists = new AgentToolAllowlistCatalog();
        SpringToolRegistryAdapter registry = new SpringToolRegistryAdapter(
                catalog, availability, new ToolMetadataCatalog());
        DefaultToolSelector selector = new DefaultToolSelector(
                registry, new DefaultToolPolicy(allowlists), allowlists);
        return new SmartToolProvider(catalog, selector, availability);
    }

    @ToolBean
    static final class CalculatorTool {
        @Tool("calculate")
        public String calculateExpression(String expression) {
            return expression;
        }
    }

    @ToolBean
    static final class WeatherTool {
        @Tool("weather")
        public String getWeather(String city) {
            return city;
        }
    }

    @ToolBean
    static final class BrowserTool {
        @Tool("browser")
        public String browserOpen(String url) {
            return url;
        }
    }

    @ToolBean
    static final class LaunchTool {
        @Tool("launch")
        public String launch(String command) {
            return command;
        }
    }

    @ToolBean
    static final class CreateDocumentTool {
        @Tool("document")
        public String createDocument(String content) {
            return content;
        }
    }
}

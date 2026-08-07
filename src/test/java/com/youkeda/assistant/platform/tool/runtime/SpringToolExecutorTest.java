package com.youkeda.assistant.platform.tool.runtime;

import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import com.youkeda.assistant.platform.agent.model.RunContext;
import com.youkeda.assistant.platform.tool.ToolExecutionResult;
import com.youkeda.assistant.platform.tool.ToolInvocation;
import com.youkeda.assistant.platform.tool.ToolSelectionContext;
import dev.langchain4j.agent.tool.Tool;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticApplicationContext;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpringToolExecutorTest {

    @Test
    void sensitiveToolRequiresApprovalBeforeExecution() {
        try (Fixture fixture = fixture(new SensitiveTool(), List.of("launch"), 1_000)) {
            ToolExecutionResult result = fixture.executor.execute(
                    new ToolInvocation("call-1", "launch", "{}"),
                    context(AgentToolAllowlistCatalog.CHAT_AGENT, Set.of("launch"), Set.of()));

            assertEquals(ToolExecutionResult.Status.REJECTED, result.status());
            assertTrue(result.output().contains("明确确认"));
        }
    }

    @Test
    void convertsToolExceptionToStableFailure() {
        try (Fixture fixture = fixture(new FailingTool(),
                List.of("calculateExpression"), 1_000)) {
            ToolExecutionResult result = fixture.executor.execute(
                    new ToolInvocation("call-1", "calculateExpression", "{}"),
                    context(AgentToolAllowlistCatalog.CHAT_AGENT,
                            Set.of("calculateExpression"), Set.of()));

            assertEquals(ToolExecutionResult.Status.FAILED, result.status());
            assertFalse(result.successful());
            assertTrue(result.output().contains("工具执行失败"));
        }
    }

    @Test
    void timesOutSingleToolWithoutBlockingAgentIndefinitely() {
        long startedAt = System.nanoTime();
        try (Fixture fixture = fixture(new SlowTool(),
                List.of("calculateExpression"), 25)) {
            ToolExecutionResult result = fixture.executor.execute(
                    new ToolInvocation("call-1", "calculateExpression", "{}"),
                    context(AgentToolAllowlistCatalog.CHAT_AGENT,
                            Set.of("calculateExpression"), Set.of()));

            long elapsedMillis = (System.nanoTime() - startedAt) / 1_000_000;
            assertEquals(ToolExecutionResult.Status.TIMEOUT, result.status());
            assertTrue(elapsedMillis < 500);
        }
    }

    @Test
    void usesToolSpecificTimeoutOverride() {
        StaticApplicationContext context = new StaticApplicationContext();
        context.getBeanFactory().registerSingleton("tool", new BrieflySlowTool());
        context.refresh();
        ToolCatalog catalog = new ToolCatalog();
        catalog.setApplicationContext(context);
        AgentToolProperties properties = new AgentToolProperties();
        properties.setDefaultAllowlist(List.of("calculateExpression"));
        properties.setExecutionTimeoutMs(10);
        properties.setExecutionTimeoutOverridesMs(Map.of("calculateExpression", 500L));
        ToolAvailabilityPolicy availability = new ToolAvailabilityPolicy(properties);
        SpringToolRegistryAdapter registry = new SpringToolRegistryAdapter(
                catalog, availability, new ToolMetadataCatalog());
        SpringToolExecutor executor = new SpringToolExecutor(catalog, registry,
                new DefaultToolPolicy(new AgentToolAllowlistCatalog()), properties);
        try {
            ToolExecutionResult result = executor.execute(
                    new ToolInvocation("call-1", "calculateExpression", "{}"),
                    context(AgentToolAllowlistCatalog.CHAT_AGENT,
                            Set.of("calculateExpression"), Set.of()));
            assertEquals(ToolExecutionResult.Status.SUCCESS, result.status());
        } finally {
            executor.close();
            context.close();
        }
    }

    private static Fixture fixture(
            Object tool,
            List<String> enabledTools,
            long timeoutMillis) {
        StaticApplicationContext context = new StaticApplicationContext();
        context.getBeanFactory().registerSingleton("tool", tool);
        context.refresh();
        ToolCatalog catalog = new ToolCatalog();
        catalog.setApplicationContext(context);
        AgentToolProperties properties = new AgentToolProperties();
        properties.setDefaultAllowlist(enabledTools);
        properties.setExecutionTimeoutMs(timeoutMillis);
        ToolAvailabilityPolicy availability = new ToolAvailabilityPolicy(properties);
        SpringToolRegistryAdapter registry = new SpringToolRegistryAdapter(
                catalog, availability, new ToolMetadataCatalog());
        DefaultToolPolicy policy = new DefaultToolPolicy(new AgentToolAllowlistCatalog());
        return new Fixture(context, new SpringToolExecutor(
                catalog, registry, policy, properties));
    }

    private static ToolSelectionContext context(
            String agentId,
            Set<String> requested,
            Set<String> approved) {
        return new ToolSelectionContext(agentId, "", "",
                new RunContext("run-1", "correlation-1", Instant.now(), Map.of()),
                requested, approved);
    }

    private record Fixture(
            StaticApplicationContext context,
            SpringToolExecutor executor) implements AutoCloseable {
        @Override public void close() {
            executor.close();
            context.close();
        }
    }

    @ToolBean
    static final class SensitiveTool {
        @Tool("launch") public String launch() {
            throw new AssertionError("sensitive tool must not execute without approval");
        }
    }

    @ToolBean
    static final class FailingTool {
        @Tool("calculate") public String calculateExpression() {
            throw new IllegalStateException("planned failure");
        }
    }

    @ToolBean
    static final class SlowTool {
        @Tool("calculate") public String calculateExpression() {
            try {
                Thread.sleep(5_000);
                return "late";
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                return "interrupted";
            }
        }
    }

    @ToolBean
    static final class BrieflySlowTool {
        @Tool("calculate") public String calculateExpression() throws InterruptedException {
            Thread.sleep(50);
            return "done";
        }
    }
}

package com.youkeda.assistant.platform.tool.runtime;

import com.youkeda.assistant.platform.tool.context.ToolExecutionContext;
import com.youkeda.assistant.platform.tool.context.ToolExecutionContextHolder;
import com.youkeda.assistant.platform.tool.ToolDecision;
import com.youkeda.assistant.platform.tool.ToolExecutionResult;
import com.youkeda.assistant.platform.tool.ToolInvocation;
import com.youkeda.assistant.platform.tool.ToolPolicy;
import com.youkeda.assistant.platform.tool.ToolRegistry;
import com.youkeda.assistant.platform.tool.ToolSelectionContext;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.service.tool.DefaultToolExecutor;
import dev.langchain4j.internal.Json;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.HashMap;

/** 现有 LangChain4j Tool 的统一策略校验、超时、异常转换和追踪入口。 */
@Component
public final class SpringToolExecutor
        implements com.youkeda.assistant.platform.tool.ToolExecutor {

    private static final Logger log = LoggerFactory.getLogger(SpringToolExecutor.class);

    private final ToolCatalog catalog;
    private final ToolRegistry registry;
    private final ToolPolicy policy;
    private final AgentToolProperties properties;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public SpringToolExecutor(
            ToolCatalog catalog,
            ToolRegistry registry,
            ToolPolicy policy,
            AgentToolProperties properties) {
        this.catalog = catalog;
        this.registry = registry;
        this.policy = policy;
        this.properties = properties;
    }

    @Override
    public ToolExecutionResult execute(
            ToolInvocation invocation,
            ToolSelectionContext context) {
        long startedAt = System.nanoTime();
        var descriptor = registry.find(invocation.toolName());
        if (descriptor.isEmpty()) {
            return result(invocation, ToolExecutionResult.Status.NOT_FOUND,
                    "未知工具: " + invocation.toolName(), false, startedAt, context);
        }
        ToolDecision decision = policy.evaluate(descriptor.get(), context);
        if (!decision.allowed()) {
            String output = decision.status() == ToolDecision.Status.APPROVAL_REQUIRED
                    ? "工具需要用户明确确认: " + invocation.toolName()
                    : "工具调用未获授权: " + invocation.toolName();
            return result(invocation, ToolExecutionResult.Status.REJECTED,
                    output, false, startedAt, context);
        }
        ToolCatalog.ToolBinding binding = catalog.bindings().get(invocation.toolName());
        if (binding == null) {
            return result(invocation, ToolExecutionResult.Status.NOT_FOUND,
                    "未知工具: " + invocation.toolName(), false, startedAt, context);
        }
        Future<String> future = executor.submit(() -> invoke(binding, invocation, context));
        try {
            long toolTimeout = properties.executionTimeoutMs(invocation.toolName());
            String output = future.get(toolTimeout, TimeUnit.MILLISECONDS);
            return result(invocation, ToolExecutionResult.Status.SUCCESS,
                    output, false, startedAt, context);
        } catch (TimeoutException error) {
            future.cancel(true);
            return result(invocation, ToolExecutionResult.Status.TIMEOUT,
                    "工具执行超时: " + invocation.toolName(), true, startedAt, context);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            future.cancel(true);
            return result(invocation, ToolExecutionResult.Status.FAILED,
                    "工具执行被中断: " + invocation.toolName(), true, startedAt, context);
        } catch (ExecutionException error) {
            return result(invocation, ToolExecutionResult.Status.FAILED,
                    "工具执行失败: " + safeMessage(error.getCause()), true, startedAt, context);
        }
    }

    private static String invoke(
            ToolCatalog.ToolBinding binding,
            ToolInvocation invocation,
            ToolSelectionContext context) throws Exception {
        ToolExecutionContextHolder.set(new ToolExecutionContext(
                context.runContext().correlationId(), context.runContext().runId(),
                invocation.callId(), String.valueOf(context.runContext().attributes()
                        .getOrDefault("knowledgeAccountId", "")),
                String.valueOf(context.runContext().attributes()
                        .getOrDefault("wechatFromUserId", ""))));
        try {
            ToolExecutionRequest request = ToolExecutionRequest.builder()
                    .id(invocation.callId())
                    .name(invocation.toolName())
                    .arguments(invocation.arguments())
                    .build();
            Object[] arguments = prepareArguments(binding.method(), request.arguments());
            try {
                binding.method().setAccessible(true);
                Object value = binding.method().invoke(binding.bean(), arguments);
                if (binding.method().getReturnType() == Void.TYPE) return "Success";
                if (value instanceof String text) return text;
                return Json.toJson(value);
            } catch (InvocationTargetException error) {
                Throwable cause = error.getCause();
                if (cause instanceof Exception exception) throw exception;
                if (cause instanceof Error fatal) throw fatal;
                throw error;
            }
        } finally {
            ToolExecutionContextHolder.clear();
        }
    }

    private static Object[] prepareArguments(Method toolMethod, String json) throws Exception {
        Method converter = DefaultToolExecutor.class.getDeclaredMethod(
                "prepareArguments", Method.class, Map.class, Object.class);
        converter.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, Object> values = Json.fromJson(json, Map.class);
        return (Object[]) converter.invoke(null, toolMethod, values, null);
    }

    private ToolExecutionResult result(
            ToolInvocation invocation,
            ToolExecutionResult.Status status,
            String output,
            boolean retryable,
            long startedAt,
            ToolSelectionContext context) {
        long durationMillis = (System.nanoTime() - startedAt) / 1_000_000;
        log.info("Tool execution: runId={}, agentId={}, skillId={}, toolName={}, "
                        + "toolExecutionDurationMs={}, toolResultStatus={}, toolOutput={}",
                context.runContext().runId(), context.agentId(), context.skillId(),
                invocation.toolName(), durationMillis, status,
                output.length() > 200 ? output.substring(0, 200) + "..." : output);
        return new ToolExecutionResult(
                invocation.callId(), invocation.toolName(), status,
                output, retryable, durationMillis);
    }

    private static String safeMessage(Throwable error) {
        if (error == null) return "unknown error";
        return error.getMessage() == null
                ? error.getClass().getSimpleName() : error.getMessage();
    }

    @PreDestroy
    void close() {
        executor.shutdownNow();
    }
}

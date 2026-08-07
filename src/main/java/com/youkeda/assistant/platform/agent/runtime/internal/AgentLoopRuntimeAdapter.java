package com.youkeda.assistant.platform.agent.runtime.internal;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoop;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopContext;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopResult;
import com.youkeda.assistant.platform.agent.workflow.contract.WorkflowTraceMetadata;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import com.youkeda.assistant.platform.agent.model.RunContext;
import com.youkeda.assistant.platform.agent.runtime.AgentDefinition;
import com.youkeda.assistant.platform.agent.runtime.AgentState;
import com.youkeda.assistant.platform.agent.runtime.PendingAction;
import com.youkeda.assistant.platform.logging.LogSupport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 兼容旧 AgentLoop 的单一适配层。 */
@Component
public final class AgentLoopRuntimeAdapter {
    private static final Logger log = LoggerFactory.getLogger(AgentLoopRuntimeAdapter.class);

    private final Map<String, AgentLoop> loops;
    private final List<AgentLoop> routingOrder;

    public AgentLoopRuntimeAdapter(List<AgentLoop> loops) {
        Map<String, AgentLoop> indexed = new LinkedHashMap<>();
        if (loops != null) loops.forEach(loop -> {
            if (indexed.putIfAbsent(loop.id(), loop) != null) {
                throw new IllegalStateException("Duplicate AgentLoop id: " + loop.id());
            }
        });
        this.loops = Map.copyOf(indexed);
        this.routingOrder = List.copyOf(indexed.values());
    }

    public String select(String input, String conversationId) {
        for (AgentLoop loop : routingOrder) {
            if (safePending(loop, conversationId)) {
                log.info("🧭 路由命中待续会话 AgentLoop: [{}]", loop.id());
                return loop.id();
            }
        }
        for (AgentLoop loop : routingOrder) {
            if (input != null && !input.isBlank() && safeSupports(loop, input)) {
                log.info("🧭 路由命中专用 AgentLoop: [{}] input={}",
                        loop.id(), LogSupport.preview(input));
                return loop.id();
            }
        }
        return "";
    }

    public boolean contains(String agentId) { return loops.containsKey(agentId); }

    public RuntimeExecution run(AgentDefinition definition,
                                AgentRequest request,
                                RunContext context) {
        AgentLoop loop = loops.get(definition.agentId());
        if (loop == null) return failure(definition, request, "AgentLoop is missing");
        log.info("🧭 执行专用 AgentLoop: [{}] 会话={}", definition.agentId(), request.conversationId());
        Map<String, Object> attributes = new LinkedHashMap<>(request.attributes());
        attributes.put("conversationKey", request.userId());
        attributes.put("requestId", request.requestId());
        attributes.put("userId", request.userId());
        try {
            AgentLoopResult legacy = loop.execute(new AgentLoopContext(request.text(), attributes));
            AgentResult result = map(legacy);
            PendingAction pending = legacy.status() == com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopStatus.PAUSED
                    ? new PendingAction.MissingInformation(legacy.output(), legacy.state().keySet())
                    : null;
            AgentState.RunStatus status = switch (legacy.status()) {
                case COMPLETED -> AgentState.RunStatus.COMPLETED;
                case PAUSED -> AgentState.RunStatus.WAITING_INPUT;
                case FAILED -> AgentState.RunStatus.FAILED;
            };
            int modelCalls = metric(legacy.state(), WorkflowTraceMetadata.MODEL_CALLS);
            int toolCalls = metric(legacy.state(), WorkflowTraceMetadata.TOOL_CALLS);
            int steps = Math.max(1, metric(legacy.state(), WorkflowTraceMetadata.STEPS));
            Set<String> actualTools = tools(legacy.state(), definition.defaultTools());
            AgentState state = state(definition, request, status, result, pending,
                    legacy.state(), steps, actualTools);
            return new RuntimeExecution(state, result, modelCalls, toolCalls,
                    legacy.status().name());
        } catch (Exception error) {
            return failure(definition, request, "AgentLoop execution failed");
        }
    }

    private static AgentResult map(AgentLoopResult result) {
        if (!result.replyRequired()) return new AgentResult.NoReplyResult();
        return switch (result.status()) {
            case COMPLETED -> new AgentResult.TextResult(result.output());
            case PAUSED -> new AgentResult.MissingInformationResult(
                    result.output(), result.state().keySet());
            case FAILED -> new AgentResult.ErrorResult(AgentResult.ErrorCode.INTERNAL_ERROR,
                    result.output().isBlank() ? "处理失败，请稍后重试。" : result.output(), true);
        };
    }

    private static RuntimeExecution failure(AgentDefinition definition,
                                            AgentRequest request,
                                            String reason) {
        AgentResult result = new AgentResult.ErrorResult(
                AgentResult.ErrorCode.INTERNAL_ERROR, "处理失败，请稍后重试。", true);
        return new RuntimeExecution(state(definition, request, AgentState.RunStatus.FAILED,
                result, null, Map.of(), 1, definition.defaultTools()), result, 0, 0, reason);
    }

    private static AgentState state(AgentDefinition definition, AgentRequest request,
                                    AgentState.RunStatus status, AgentResult result,
                                    PendingAction pending, Map<String, Object> variables,
                                    int steps, Set<String> tools) {
        return new AgentState(request.context().runId(), definition.agentId(), request.userId(),
                request.conversationId(), steps, request.context().runId() + ":" + steps, status,
                request.content(), List.of(), selectedSkill(definition), tools, pending,
                namespace(variables), result, request.context().startedAt());
    }

    private static int metric(Map<String, Object> values, String key) {
        Object value = values == null ? null : values.get(key);
        return value instanceof Number number ? number.intValue() : 0;
    }

    private static Set<String> tools(Map<String, Object> values, Set<String> fallback) {
        Object value = values == null ? null : values.get(WorkflowTraceMetadata.TOOLS);
        if (!(value instanceof String names) || names.isBlank()) return fallback;
        return java.util.Arrays.stream(names.split(","))
                .map(String::trim).filter(name -> !name.isBlank())
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    private static String selectedSkill(AgentDefinition definition) {
        return definition.allowedSkills().size() == 1
                ? definition.allowedSkills().iterator().next() : "";
    }

    private static Map<String, Object> namespace(Map<String, Object> variables) {
        if (variables == null || variables.isEmpty()) return Map.of();
        Map<String, Object> namespaced = new LinkedHashMap<>();
        variables.forEach((key, value) -> {
            Object safeValue = safeVariable(value);
            if (safeValue == null) return;
            String cleaned = String.valueOf(key).replaceAll("[^a-zA-Z0-9]", "");
            if (cleaned.isBlank()) cleaned = "value";
            cleaned = Character.toLowerCase(cleaned.charAt(0)) + cleaned.substring(1);
            namespaced.put("workflow." + cleaned, safeValue);
        });
        return namespaced;
    }

    private static Object safeVariable(Object value) {
        if (value == null || value instanceof String || value instanceof Number
                || value instanceof Boolean || value instanceof Enum<?>) return value;
        return null;
    }

    private static boolean safeSupports(AgentLoop loop, String input) {
        try { return loop.supports(input); } catch (RuntimeException ignored) { return false; }
    }

    private static boolean safePending(AgentLoop loop, String conversationId) {
        try { return loop.hasPendingSession(conversationId); }
        catch (RuntimeException ignored) { return false; }
    }
}

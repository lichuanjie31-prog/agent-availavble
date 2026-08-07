package com.youkeda.assistant.infrastructure.qwen.langgraph;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.infrastructure.qwen.langgraph.node.LlmCallNode;
import com.youkeda.assistant.infrastructure.qwen.langgraph.node.ToolExecutionNode;
import com.youkeda.assistant.platform.agent.workflow.contract.MultimodalPart;
import com.youkeda.assistant.platform.logging.LogSupport;
import com.youkeda.assistant.platform.agent.runtime.concurrency.UserConcurrencyGuard;
import com.youkeda.assistant.infrastructure.persistence.memory.AgentMemoryManager;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.action.NodeAction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.Optional;
import java.util.Set;

import static org.bsc.langgraph4j.StateGraph.END;
import static org.bsc.langgraph4j.StateGraph.START;
import static org.bsc.langgraph4j.action.AsyncEdgeAction.edge_async;
import static org.bsc.langgraph4j.action.AsyncNodeAction.node_async;

/** 默认 LangGraph 工作流，只识别渠道无关请求和结果。 */
@Component
public final class LangGraphAgentWorkflow {
    private static final String SKIP_LEGACY_IMAGE_ROUTER = "skipLegacyImageRouter";

    private static final Logger log = LoggerFactory.getLogger(LangGraphAgentWorkflow.class);
    static final String LLM_CALL = "llm_call";
    static final String EXECUTE_TOOLS = "execute_tools";
    static final String ROUTE_TOOLS = "tools";
    static final String ROUTE_END = "end";
    static final int MAX_TOOL_ROUNDS = 4;
    static final int MAX_RIDE_HAILING_TOOL_ROUNDS = 6;
    static final int MAX_LARK_APPROVAL_TOOL_ROUNDS = 3;
    static final String FALLBACK = "暂时无法完成该请求，请补充更明确的信息后重试。";
    static final String QUOTA_FALLBACK = "当前模型服务额度不足，请稍后重试。";
    static final String ACCESS_FALLBACK = "当前模型服务配置不可用，请联系管理员检查配置。";

    private final CompiledGraph<AgentState> graph;
    private final ImageRequestRouter imageRequestRouter;
    private final UserConcurrencyGuard concurrencyGuard;
    private final AgentMemoryManager memoryManager;
    private final ToolExecutionNode toolExecutionNode;
    private final ObjectMapper objectMapper;
    private final ThreadLocal<PendingSnapshot> pendingSnapshot = new ThreadLocal<>();
    private final ThreadLocal<ExecutionSummary> executionSummary = new ThreadLocal<>();

    @Autowired
    public LangGraphAgentWorkflow(
            LlmCallNode llmCallNode,
            ToolExecutionNode toolExecutionNode,
            ImageRequestRouter imageRequestRouter,
            UserConcurrencyGuard concurrencyGuard,
            AgentMemoryManager memoryManager,
            ObjectMapper objectMapper) {
        this((NodeAction<AgentState>) llmCallNode,
                (NodeAction<AgentState>) toolExecutionNode,
                imageRequestRouter, concurrencyGuard, memoryManager, objectMapper);
    }

    LangGraphAgentWorkflow(
            NodeAction<AgentState> llmCallNode,
            NodeAction<AgentState> toolExecutionNode,
            ImageRequestRouter imageRequestRouter,
            UserConcurrencyGuard concurrencyGuard,
            AgentMemoryManager memoryManager,
            ObjectMapper objectMapper) {
        this.imageRequestRouter = imageRequestRouter;
        this.concurrencyGuard = concurrencyGuard;
        this.memoryManager = memoryManager;
        this.objectMapper = objectMapper;
        this.toolExecutionNode = toolExecutionNode instanceof ToolExecutionNode node ? node : null;
        try {
            //langgraph的图编排
            graph = new StateGraph<>(AgentState::new)
                    .addNode(LLM_CALL, node_async(llmCallNode))
                    .addNode(EXECUTE_TOOLS, node_async(toolExecutionNode))
                    .addEdge(START, LLM_CALL)
                    .addConditionalEdges(LLM_CALL,
                            edge_async(LangGraphAgentWorkflow::routeAfterModel),
                            Map.of(ROUTE_TOOLS, EXECUTE_TOOLS, ROUTE_END, END))
                    .addConditionalEdges(EXECUTE_TOOLS,
                            edge_async(LangGraphAgentWorkflow::routeAfterTools),
                            Map.of(ROUTE_END, END, "model", LLM_CALL))
                    .compile();
        } catch (Exception error) {
            throw new IllegalStateException("Cannot compile agent graph", error);
        }
    }

    public AgentResult execute(AgentRequest request) {
        return execute(request, "chat-agent");
    }

    public AgentResult execute(AgentRequest request, String agentId) {
        pendingSnapshot.remove();
        executionSummary.remove();
        AtomicReference<AgentResult> result = new AtomicReference<>();
        concurrencyGuard.runSerialized(request.conversationId(), () -> {
            var image = Boolean.TRUE.equals(request.attributes().get(SKIP_LEGACY_IMAGE_ROUTER))
                    ? Optional.<AgentResult>empty() : imageRequestRouter.tryHandle(request.text());
            if (image.isPresent()) {
                result.set(handleLegacyImage(request, image.get()));
            } else {
                result.set(executeGraph(request, agentId));
            }
        });
        return result.get();
    }

    private AgentResult handleLegacyImage(AgentRequest request, AgentResult image) {
        var started = memoryManager.startTurn(memoryKey(request), request.requestId(),
                dev.langchain4j.data.message.UserMessage.from(request.text()));
        if (started.duplicate()) return new AgentResult.TextResult(started.existingAnswer());
        memoryManager.add(memoryKey(request), started.turnId(),
                dev.langchain4j.data.message.AiMessage.from("Image generated"));
        memoryManager.completeTurn(started.turnId());
        return image;
    }

    private AgentResult executeGraph(AgentRequest request, String agentId) {
        String turnId = null;
        try {
            var started = memoryManager.startTurn(memoryKey(request), request.requestId(),
                    userMessage(request));
            turnId = started.turnId();
            if (started.duplicate()) {
                return new AgentResult.TextResult(started.existingAnswer().isBlank()
                        ? "该消息正在处理中，请稍后。" : started.existingAnswer());
            }
            log.info("🤖 Agent 开始执行 [agentId={}] 消息: {}",
                    agentId, LogSupport.preview(request.text()));
            AgentState state = graph.invoke(initialState(request, turnId, agentId))
                    .orElseThrow(() -> new IllegalStateException("Agent graph returned no state"));
            return resolveState(request, turnId, state);
        } catch (Exception error) {
            if (turnId != null) memoryManager.failTurn(turnId);
            log.error("❌ Agent 执行失败 [requestId={}, runId={}]",
                    request.requestId(), request.context().runId(), error);
            return new AgentResult.ErrorResult(
                    AgentResult.ErrorCode.INTERNAL_ERROR, FALLBACK, true);
        }
    }

    public Optional<PendingSnapshot> takePendingSnapshot() {
        PendingSnapshot snapshot = pendingSnapshot.get();
        pendingSnapshot.remove();
        return Optional.ofNullable(snapshot);
    }

    public ExecutionSummary takeExecutionSummary() {
        ExecutionSummary summary = executionSummary.get();
        executionSummary.remove();
        return summary == null ? ExecutionSummary.empty() : summary;
    }

    public AgentResult resumeApproved(AgentRequest request, PendingSnapshot snapshot) {
        pendingSnapshot.remove();
        if (toolExecutionNode == null) {
            return new AgentResult.ErrorResult(
                    AgentResult.ErrorCode.INTERNAL_ERROR, FALLBACK, true);
        }
        try {
            Map<String, Object> values = snapshot.toState();
            AgentState toolState = new AgentState(values);
            Map<String, Object> toolUpdates = toolExecutionNode.apply(toolState);
            values = new java.util.LinkedHashMap<>(values);
            values.putAll(toolUpdates);
            values.remove(AgentState.PENDING_APPROVAL);
            AgentState state = graph.invoke(values)
                    .orElseThrow(() -> new IllegalStateException("Agent graph returned no state"));
            return resolveState(request, snapshot.turnId(), state);
        } catch (Exception error) {
            memoryManager.failTurn(snapshot.turnId());
            log.error("❌ Agent 恢复执行失败 [requestId={}, runId={}]",
                    request.requestId(), request.context().runId(), error);
            return new AgentResult.ErrorResult(
                    AgentResult.ErrorCode.INTERNAL_ERROR, FALLBACK, true);
        }
    }

    private AgentResult resolveState(AgentRequest request, String turnId, AgentState state) {
        executionSummary.set(ExecutionSummary.from(state));
        if (state.error().isPresent()) {
            String safe = userFacingError(state.error().get());
            log.warn("⚠️ Agent 出错 [agentId={}] 错误={}",
                    state.agentId(), LogSupport.preview(state.error().get()));
            memoryManager.add(memoryKey(request), turnId,
                    dev.langchain4j.data.message.AiMessage.from(safe));
            memoryManager.failTurn(turnId);
            return new AgentResult.ErrorResult(AgentResult.ErrorCode.MODEL_FAILURE, safe, true);
        }
        if (state.finalAnswer().isPresent()) {
            memoryManager.completeTurn(turnId);
            log.info("✅ Agent 完成 [agentId={}] 轮次={} 回答: {}",
                    state.agentId(), state.iterationCount(),
                    LogSupport.preview(state.finalAnswer().get()));
            return new AgentResult.TextResult(state.finalAnswer().get());
        }
        if (needsApproval(state)) {
            var approval = state.pendingApproval().orElseThrow();
            pendingSnapshot.set(PendingSnapshot.from(state));
            String prompt = approvalSummary(state.pendingToolCalls());
            return new AgentResult.PendingApprovalResult(
                    prompt, approval.skillId(),
                    Map.of("toolNames", state.pendingToolCalls().stream()
                            .map(PendingToolCall::name).toList()));
        }
        memoryManager.failTurn(turnId);
        return new AgentResult.ErrorResult(
                AgentResult.ErrorCode.MODEL_FAILURE, FALLBACK, true);
    }

    private static Map<String, Object> initialState(
            AgentRequest request, String turnId, String agentId) {
        Map<String, Object> state = new java.util.LinkedHashMap<>();
        state.put(AgentState.USER_ID, memoryKey(request));
        state.put(AgentState.MESSAGE_ID, request.requestId().hashCode() & 0xffffffffL);
        state.put(AgentState.TURN_ID, turnId);
        state.put(AgentState.CURRENT_QUERY, request.text());
        state.put(AgentState.MESSAGES, List.of());
        state.put(AgentState.PENDING_TOOL_CALLS, List.of());
        state.put(AgentState.ITERATION_COUNT, 0);
        state.put(AgentState.LAST_TOOL_NAMES, List.of());
        state.put(AgentState.ACTIVE_SKILL_NAMES, List.of());
        state.put(AgentState.ALLOWED_TOOL_NAMES, java.util.Set.of());
        state.put(AgentState.TOOL_FAILURE_COUNT, 0);
        state.put(AgentState.EXECUTED_TOOL_SIGNATURES, java.util.Set.of());
        state.put(AgentState.APPROVED_TOOL_NAMES, java.util.Set.of());
        state.put(AgentState.AGENT_ID, agentId);
        state.put(AgentState.INTENT,
                String.valueOf(request.attributes().getOrDefault("intent", "")));
        Object knowledgeAccountId = request.attributes().get("knowledgeAccountId");
        if (knowledgeAccountId != null) {
            state.put(AgentState.KNOWLEDGE_ACCOUNT_ID, String.valueOf(knowledgeAccountId));
        }
        Object wechatFromUserId = request.attributes().get("wechatFromUserId");
        if (wechatFromUserId != null) {
            state.put(AgentState.WECHAT_FROM_USER_ID, String.valueOf(wechatFromUserId));
        }
        return Map.copyOf(state);
    }

    private static dev.langchain4j.data.message.UserMessage userMessage(AgentRequest request) {
        List<MultimodalPart> parts = multimodalParts(request.content());
        if (parts.isEmpty()) {
            return dev.langchain4j.data.message.UserMessage.from(request.text());
        }
        List<dev.langchain4j.data.message.Content> contents = new ArrayList<>();
        contents.add(dev.langchain4j.data.message.TextContent.from(request.text()));
        parts.forEach(part -> contents.add(
                dev.langchain4j.data.message.ImageContent.from(part.data())));
        return dev.langchain4j.data.message.UserMessage.from(contents);
    }

    private static List<MultimodalPart> multimodalParts(AgentRequest.MessageContent content) {
        if (content instanceof AgentRequest.ImageContent image) {
            return List.of(new MultimodalPart("image_url", image.reference()));
        }
        if (content instanceof AgentRequest.CompositeContent composite) {
            return composite.parts().stream()
                    .filter(AgentRequest.ImageContent.class::isInstance)
                    .map(AgentRequest.ImageContent.class::cast)
                    .map(image -> new MultimodalPart("image_url", image.reference()))
                    .toList();
        }
        return List.of();
    }

    private static String memoryKey(AgentRequest request) {
        return request.userId() + ":" + request.conversationId();
    }

    static String routeAfterModel(AgentState state) {
        if (state.finalAnswer().isPresent() || state.error().isPresent()) return ROUTE_END;
        if (needsApproval(state)) return ROUTE_END;
        int toolRoundLimit = toolRoundLimit(state);
        if (!state.pendingToolCalls().isEmpty()
                && state.iterationCount() < toolRoundLimit) return ROUTE_TOOLS;
        return ROUTE_END;
    }

    private static boolean needsApproval(AgentState state) {
        var approval = state.pendingApproval();
        if (approval.isEmpty()) return false;
        Set<String> sensitive = approval.get().sensitiveToolNames();
        if (sensitive == null || sensitive.isEmpty()) return false;
        return state.pendingToolCalls().stream()
                .anyMatch(call -> sensitive.contains(call.name())
                        && !state.approvedToolNames().contains(call.name()));
    }

    private static int toolRoundLimit(AgentState state) {
        if (state.activeSkillNames().contains("ride-hailing")) {
            return MAX_RIDE_HAILING_TOOL_ROUNDS;
        }
        if (state.activeSkillNames().contains("lark-approval")) {
            return MAX_LARK_APPROVAL_TOOL_ROUNDS;
        }
        return MAX_TOOL_ROUNDS;
    }

    static String routeAfterTools(AgentState state) {
        return state.error().isPresent() ? ROUTE_END : "model";
    }

    /**
     * 从 submitLarkApproval 的工具调用参数中生成审批摘要，作为用户确认提示。
     * 无法解析时回退到通用提示。
     */
    private String approvalSummary(List<PendingToolCall> pendingToolCalls) {
        for (PendingToolCall call : pendingToolCalls) {
            if (!"submitLarkApproval".equals(call.name())) continue;
            try {
                JsonNode args = objectMapper.readTree(call.arguments());
                String approvalType = textOrEmpty(args, "approvalType");
                String startTime = textOrEmpty(args, "startTime");
                String endTime = textOrEmpty(args, "endTime");
                String reason = textOrEmpty(args, "reason");
                String leaveType = textOrEmpty(args, "leaveType");
                StringBuilder summary = new StringBuilder("即将为您提交");
                summary.append(approvalTypeLabel(approvalType));
                summary.append("审批，请确认以下信息：\n");
                if (!leaveType.isBlank()) summary.append("- 类型：").append(leaveType).append("\n");
                if (!startTime.isBlank() && !endTime.isBlank()) {
                    summary.append("- 时间：").append(startTime).append(" 至 ").append(endTime).append("\n");
                }
                if (!reason.isBlank()) summary.append("- 事由：").append(reason).append("\n");
                summary.append("\n回复“确认”后提交，回复“取消”放弃。");
                return summary.toString();
            } catch (Exception ignored) {
                break;
            }
        }
        return "即将提交审批，回复“确认”后继续，回复“取消”放弃。";
    }

    private static String approvalTypeLabel(String approvalType) {
        if (approvalType == null) return "";
        return switch (approvalType) {
            case "leave" -> "请假";
            case "overtime" -> "加班";
            case "expense" -> "报销";
            default -> approvalType;
        };
    }

    private static String textOrEmpty(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? "" : value.asText("").trim();
    }

    static String userFacingError(String error) {
        if (error != null) {
            String normalized = error.toLowerCase(java.util.Locale.ROOT);
            if (normalized.contains("insufficient_quota")
                    || normalized.contains("free quota has been exhausted")) {
                return QUOTA_FALLBACK;
            }
            if (normalized.contains("access_denied")
                    || normalized.contains("workspace endpoint access denied")) {
                return ACCESS_FALLBACK;
            }
        }
        return FALLBACK;
    }

    public record PendingSnapshot(
            String userId,
            String turnId,
            String currentQuery,
            List<PendingToolCall> pendingToolCalls,
            int iterationCount,
            List<String> activeSkillNames,
            Set<String> allowedToolNames,
            Set<String> executedToolSignatures,
            int toolFailureCount,
            String agentId,
            String knowledgeAccountId,
            String intent) {

        private static PendingSnapshot from(AgentState state) {
            return new PendingSnapshot(state.userId(), state.turnId(), state.currentQuery(),
                    state.pendingToolCalls(), state.iterationCount(), state.activeSkillNames(),
                    state.allowedToolNames(), state.executedToolSignatures(),
                    state.toolFailureCount(), state.agentId(), state.knowledgeAccountId(),
                    state.intent());
        }

        private Map<String, Object> toState() {
            Map<String, Object> values = new java.util.LinkedHashMap<>();
            values.put(AgentState.USER_ID, userId);
            values.put(AgentState.TURN_ID, turnId);
            values.put(AgentState.CURRENT_QUERY, currentQuery);
            values.put(AgentState.MESSAGES, List.of());
            values.put(AgentState.PENDING_TOOL_CALLS, pendingToolCalls);
            values.put(AgentState.ITERATION_COUNT, iterationCount);
            values.put(AgentState.LAST_TOOL_NAMES, pendingToolCalls.stream()
                    .map(PendingToolCall::name).toList());
            values.put(AgentState.ACTIVE_SKILL_NAMES, activeSkillNames);
            values.put(AgentState.ALLOWED_TOOL_NAMES, allowedToolNames);
            values.put(AgentState.APPROVED_TOOL_NAMES, pendingToolCalls.stream()
                    .map(PendingToolCall::name).collect(java.util.stream.Collectors.toSet()));
            values.put(AgentState.EXECUTED_TOOL_SIGNATURES, executedToolSignatures);
            values.put(AgentState.TOOL_FAILURE_COUNT, toolFailureCount);
            values.put(AgentState.AGENT_ID, agentId);
            values.put(AgentState.KNOWLEDGE_ACCOUNT_ID, knowledgeAccountId);
            values.put(AgentState.INTENT, intent);
            return values;
        }
    }

    public record ExecutionSummary(
            int modelCalls, int toolCalls, String skillId, Set<String> toolNames) {
        static ExecutionSummary from(AgentState state) {
            Set<String> names = state.executedToolSignatures().stream()
                    .map(ExecutionSummary::toolName)
                    .filter(name -> !name.isBlank())
                    .collect(java.util.stream.Collectors.toUnmodifiableSet());
            String skill = state.activeSkillNames().isEmpty()
                    ? "" : state.activeSkillNames().get(0);
            return new ExecutionSummary(state.iterationCount(), names.size(), skill, names);
        }

        private static String toolName(String signature) {
            int separator = signature.indexOf(':');
            return separator < 0 ? signature : signature.substring(0, separator);
        }

        static ExecutionSummary empty() {
            return new ExecutionSummary(0, 0, "", Set.of());
        }
    }
}

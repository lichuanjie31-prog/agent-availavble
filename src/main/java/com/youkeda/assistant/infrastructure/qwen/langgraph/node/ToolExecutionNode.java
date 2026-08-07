package com.youkeda.assistant.infrastructure.qwen.langgraph.node;

import com.youkeda.assistant.infrastructure.qwen.langgraph.AgentState;
import com.youkeda.assistant.infrastructure.qwen.langgraph.PendingToolCall;
import com.youkeda.assistant.infrastructure.persistence.memory.AgentMemoryManager;
import com.youkeda.assistant.platform.logging.LogSupport;
import com.youkeda.assistant.platform.tool.runtime.AgentToolCall;
import com.youkeda.assistant.platform.tool.runtime.AgentToolRegistry;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import org.bsc.langgraph4j.action.NodeAction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.LinkedHashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * 执行模型选择的工具，并把结果写回下一轮 Observation。
 */
@Component
public final class ToolExecutionNode implements NodeAction<AgentState> {

    private static final Logger log =
            LoggerFactory.getLogger(ToolExecutionNode.class);

    private final AgentMemoryManager memoryManager;
    private final AgentToolRegistry toolRegistry;

    public ToolExecutionNode(
            AgentMemoryManager memoryManager,
            AgentToolRegistry toolRegistry) {
        this.memoryManager = memoryManager;
        this.toolRegistry = toolRegistry;
    }

    @Override
    public Map<String, Object> apply(AgentState state) {
        int consecutiveFailures = state.toolFailureCount();
        var signatures = new LinkedHashSet<>(state.executedToolSignatures());
        // 已批准并执行过的敏感工具不再重复执行（参数变化也不允许），
        // 避免 resumeApproved 后 LLM 再次发起 submitLarkApproval 造成重复提交。
        Set<String> alreadyApproved = state.approvedToolNames();
        for (PendingToolCall pending : state.pendingToolCalls()) {
            long startedAt = System.nanoTime();
            var call = new AgentToolCall(
                    pending.id(), pending.name(), pending.arguments());
            String signature = pending.name() + ":" + pending.arguments();
            boolean alreadyExecuted = alreadyApproved.contains(pending.name())
                    && state.executedToolSignatures().stream()
                            .anyMatch(sig -> sig.startsWith(pending.name() + ":"));
            var result = alreadyExecuted || !signatures.add(signature)
                    ? com.youkeda.assistant.platform.tool.runtime.AgentToolResult.failure(
                    call, "重复的 Tool 调用已被 Runtime 阻止", false)
                    : toolRegistry.execute(call, new AgentToolRegistry.ExecutionContext(
                    state.userId(), state.turnId(), state.allowedToolNames(),
                    state.agentId(), String.join(",", state.activeSkillNames()),
                    state.approvedToolNames(), state.knowledgeAccountId(),
                    state.wechatFromUserId()));
            consecutiveFailures = result.successful() ? 0 : consecutiveFailures + 1;
            memoryManager.add(
                    state.userId(),
                    state.turnId(),
                    ToolExecutionResultMessage.from(
                            result.callId(), result.toolName(), result.output()));
            long durationMs = (System.nanoTime() - startedAt) / 1_000_000;
            if (result.successful()) {
                log.info("✅ 工具执行成功 [{}] 耗时={}ms 轮次={} output={}",
                        result.toolName(), durationMs, state.iterationCount(),
                        LogSupport.preview(result.output()));
            } else {
                log.warn("❌ 工具执行失败 [{}] 耗时={}ms 轮次={}: {}",
                        result.toolName(), durationMs, state.iterationCount(),
                        LogSupport.preview(result.output()));
            }
        }
        Map<String, Object> updates = new HashMap<>();
        updates.put(AgentState.PENDING_TOOL_CALLS, List.of());
        updates.put(AgentState.TOOL_FAILURE_COUNT, consecutiveFailures);
        updates.put(AgentState.EXECUTED_TOOL_SIGNATURES, Set.copyOf(signatures));
        if (consecutiveFailures >= 3) {
            updates.put(AgentState.ERROR, "连续 Tool 调用失败，Runtime 已终止本轮执行");
        }
        // 注意：单个工具失败（如 getLarkApprovalDefinition）不设置 ERROR，
        // 让失败结果作为 ToolExecutionResultMessage 进入下一轮 LLM 上下文，
        // 由 LLM 自行判断是询问用户还是引导手动操作，避免误终止可恢复流程。
        return updates;
    }
}

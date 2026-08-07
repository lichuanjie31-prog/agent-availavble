package com.youkeda.assistant.infrastructure.qwen.langgraph.node;

import com.youkeda.assistant.platform.skill.LoadedSkill;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.output.Response;
import dev.langchain4j.service.tool.ToolExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * LlmCallNode 的纯函数辅助集，分离出工具过滤和模型重试逻辑，避免主类行数超限。
 */
final class LlmCallSupport {

    private static final Logger log = LoggerFactory.getLogger(LlmCallSupport.class);

    private LlmCallSupport() {}

    /**
     * 飞书审批工具暴露控制。
     * - NoSkill 下移除 submitLarkApproval：避免在普通对话中误调用提交审批。
     * - lark-approval skill 激活时保留 getLarkApprovalDefinition：
     *   允许 LLM 主动查询模板字段，避免在不知道字段名时反复询问用户。
     */
    static Map<ToolSpecification, ToolExecutor> filterLarkApprovalTools(
            Map<ToolSpecification, ToolExecutor> tools, LoadedSkill skill) {
        if (tools == null || tools.isEmpty()) return tools;
        boolean noSkill = skill.noSkill();
        if (!noSkill) return tools;
        Map<ToolSpecification, ToolExecutor> filtered = new LinkedHashMap<>();
        for (var entry : tools.entrySet()) {
            String name = entry.getKey().name();
            if ("submitLarkApproval".equals(name)) continue;
            filtered.put(entry.getKey(), entry.getValue());
        }
        return filtered;
    }

    /**
     * 调用模型并支持指数退避重试。
     * <p>单次 LLM 超时由 OpenAiChatModel.timeout 控制（120s），
     * 这里覆盖超时/网络抖动异常：最多 2 次尝试（首调 + 1 次重试），间隔 2s。
     * 总最坏时长 ≈ 120 + 2 + 120 = 242s，留余量给 chat-agent 250s 总超时。
     */
    static Response<AiMessage> callWithRetry(ChatLanguageModel model,
                                             List<ChatMessage> messages,
                                             List<ToolSpecification> tools) {
        int maxAttempts = 2;
        long backoffMillis = 2000L;
        Exception lastError = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                if (tools != null && !tools.isEmpty()) {
                    return model.generate(messages, tools);
                }
                return model.generate(messages);
            } catch (Exception error) {
                lastError = error;
                if (attempt == maxAttempts) break;
                log.warn("⚠️ 模型调用第 {} 次失败: {}，{}ms 后重试",
                        attempt, error.getMessage(), backoffMillis);
                try {
                    Thread.sleep(backoffMillis);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException("模型重试等待被中断", ie);
                }
                backoffMillis *= 2;
            }
        }
        throw new RuntimeException("模型调用失败（已重试 " + (maxAttempts - 1) + " 次）", lastError);
    }
}

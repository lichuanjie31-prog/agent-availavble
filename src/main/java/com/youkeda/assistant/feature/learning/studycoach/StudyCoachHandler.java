package com.youkeda.assistant.feature.learning.studycoach;

import com.youkeda.assistant.feature.learning.application.StudyCoachService;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import com.youkeda.assistant.platform.agent.model.RunContext;
import com.youkeda.assistant.platform.agent.runtime.AgentDefinition;
import com.youkeda.assistant.platform.agent.runtime.AgentState;
import com.youkeda.assistant.platform.agent.runtime.RuntimeServices;
import com.youkeda.assistant.platform.agent.runtime.StepBudget;
import com.youkeda.assistant.platform.agent.runtime.internal.AgentRuntimeHandler;
import com.youkeda.assistant.platform.agent.runtime.internal.RuntimeExecution;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopContext;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopResult;
import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopStatus;
import com.youkeda.assistant.platform.tool.ToolExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/**
 * 学习督学统一 Handler — 直接调用 StudyCoachService，不再经过 AgentLoopRuntimeAdapter。
 *
 * <p>修复 user_id 过长问题：对超长微信 userId 进行截断/哈希处理。
 */
@Component
public final class StudyCoachHandler implements AgentRuntimeHandler {
    private static final Logger log = LoggerFactory.getLogger(StudyCoachHandler.class);
    private static final int MAX_USER_ID_LENGTH = 190;

    private final StudyCoachService service;
    private final ToolExecutor toolExecutor;

    public StudyCoachHandler(StudyCoachService service, ToolExecutor toolExecutor) {
        this.service = Objects.requireNonNull(service, "service must not be null");
        this.toolExecutor = Objects.requireNonNull(toolExecutor, "toolExecutor must not be null");
    }

    @Override
    public String agentId() {
        return StudyCoachAgentLoop.ID;
    }

    @Override
    public RuntimeExecution run(AgentDefinition definition, AgentRequest request, RunContext context) {
        String input = request.text();

        // --- 补全 ---
        if (input == null || input.isBlank()) {
            return paused(definition, request, context,
                    "请描述您的学习需求，例如：\n"
                    + "- 帮我制定今天的学习计划\n- 今天有哪些学习任务\n- 提醒我做数学练习题");
        }
        if (isVagueQuery(input)) {
            return paused(definition, request, context,
                    "请告诉我具体的学习内容，例如：\n"
                    + "- 我想重点复习数学的三角函数\n- 今天有 2 小时学习时间，帮我安排\n- 我的英语单词需要复习");
        }

        // 安全化 userId，防止微信长 ID 超长
        String safeUserId = safeUserId(request.userId());

        StepBudget budget = StepBudget.defaults();
        RuntimeServices services = new RuntimeServices(
                toolExecutor, budget, context, definition.agentId(),
                request.attributes().getOrDefault("intent", "study-coach").toString());

        // 构建属性，使用安全的 userId
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put("conversationKey", safeUserId);
        attributes.put("requestId", request.requestId());
        attributes.put("userId", safeUserId);
        String eventType = request.attributes().getOrDefault("eventType",
                StudyCoachService.USER_MESSAGE).toString();
        attributes.put("eventType", eventType);

        try {
            AgentLoopResult legacyResult = service.handle(
                    new AgentLoopContext(input, attributes));

            AgentResult result = mapResult(legacyResult);
            var pending = legacyResult.status() == AgentLoopStatus.PAUSED
                    ? new com.youkeda.assistant.platform.agent.runtime.PendingAction.MissingInformation(
                            legacyResult.output(), legacyResult.state().keySet())
                    : null;

            AgentState.RunStatus status = switch (legacyResult.status()) {
                case COMPLETED -> AgentState.RunStatus.COMPLETED;
                case PAUSED -> AgentState.RunStatus.WAITING_INPUT;
                case FAILED -> AgentState.RunStatus.FAILED;
            };

            AgentState state = new AgentState(context.runId(), definition.agentId(),
                    safeUserId, request.conversationId(), 1, context.runId() + ":1",
                    status, request.content(), List.of(),
                    selectedSkill(definition),
                    definition.defaultTools(), pending, Map.of(), result,
                    context.startedAt());

            return new RuntimeExecution(state, result, 1, 0, legacyResult.status().name());
        } catch (Exception e) {
            log.error("学习督学执行异常: input={}", truncate(input, 60), e);
            return failedExecution(definition, request, context,
                    "学习督学暂时无法处理，请稍后重试。");
        }
    }

    private static AgentResult mapResult(AgentLoopResult result) {
        if (!result.replyRequired()) return new AgentResult.NoReplyResult();
        return switch (result.status()) {
            case COMPLETED -> new AgentResult.TextResult(result.output());
            case PAUSED -> new AgentResult.MissingInformationResult(
                    result.output(), result.state().keySet());
            case FAILED -> new AgentResult.ErrorResult(AgentResult.ErrorCode.INTERNAL_ERROR,
                    result.output().isBlank() ? "处理失败，请稍后重试。" : result.output(), true);
        };
    }

    /**
     * 安全化 userId：超过 190 字符时使用 SHA-256 哈希的前 32 字符。
     */
    static String safeUserId(String raw) {
        if (raw == null || raw.isBlank()) return "unknown";
        if (raw.length() <= MAX_USER_ID_LENGTH) return raw;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 16 && i < hash.length; i++) {
                sb.append(String.format("%02x", hash[i]));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            return raw.substring(0, MAX_USER_ID_LENGTH);
        }
    }

    private static RuntimeExecution paused(AgentDefinition definition, AgentRequest request,
                                           RunContext context, String prompt) {
        AgentResult result = new AgentResult.MissingInformationResult(prompt, Set.of());
        AgentState state = new AgentState(context.runId(), definition.agentId(), request.userId(),
                request.conversationId(), 0, context.runId() + ":0",
                AgentState.RunStatus.WAITING_INPUT,
                request.content(), List.of(), "", definition.defaultTools(),
                new com.youkeda.assistant.platform.agent.runtime.PendingAction.MissingInformation(
                        prompt, Set.of()),
                Map.of(), result, context.startedAt());
        return new RuntimeExecution(state, result, 0, 0, "PAUSED");
    }

    private static RuntimeExecution failedExecution(AgentDefinition definition,
                                                    AgentRequest request,
                                                    RunContext context, String message) {
        AgentResult result = new AgentResult.ErrorResult(
                AgentResult.ErrorCode.INTERNAL_ERROR, message, true);
        AgentState state = new AgentState(context.runId(), definition.agentId(), request.userId(),
                request.conversationId(), 1, context.runId() + ":1",
                AgentState.RunStatus.FAILED,
                request.content(), List.of(), "", definition.defaultTools(), null,
                Map.of(), result, context.startedAt());
        return new RuntimeExecution(state, result, 0, 0, "FAILED");
    }

    private static boolean isVagueQuery(String text) {
        String t = text.trim();
        if (t.length() > 4) return false;
        return !t.matches(".*[数学语文英语物理化学科目课时].*");
    }

    private static String selectedSkill(AgentDefinition definition) {
        return definition.allowedSkills().size() == 1
                ? definition.allowedSkills().iterator().next() : "";
    }

    private static String truncate(String text, int maxLen) {
        if (text == null) return "";
        text = text.replace("\n", " ").trim();
        return text.length() > maxLen ? text.substring(0, maxLen) + "..." : text;
    }
}

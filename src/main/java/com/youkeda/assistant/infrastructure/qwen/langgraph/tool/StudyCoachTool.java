package com.youkeda.assistant.infrastructure.qwen.langgraph.tool;

import com.youkeda.assistant.platform.agent.workflow.contract.*;
import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import com.youkeda.assistant.platform.tool.context.ToolExecutionContext;
import com.youkeda.assistant.platform.tool.context.ToolExecutionContextHolder;
import com.youkeda.assistant.feature.learning.application.StudyCoachService;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
@ToolBean
public final class StudyCoachTool {
    private final StudyCoachService service;

    public StudyCoachTool(StudyCoachService service) {
        this.service = service;
    }

    @Tool("学习计划与每日督学。用户要制定/查看/调整/暂停/恢复/取消学习计划，"
            + "或用自然语言汇报学习进度时调用。userMessage必须完整保留用户原话；"
            + "不要用于普通知识问答。")
    public String studyCoach(
            @P("用户本次完整原话") String userMessage,
            @P(value = "用户明确提到的计划名称；未提到时留空", required = false) String planName) {
        ToolExecutionContext trusted = ToolExecutionContextHolder.require();
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put("conversationKey", trusted.userId());
        attributes.put("turnId", trusted.turnId());
        attributes.put("toolCallId", trusted.toolCallId());
        attributes.put("eventType", StudyCoachService.USER_MESSAGE);
        if (planName != null && !planName.isBlank()) attributes.put("planName", planName.trim());
        AgentLoopResult result = service.handle(
                new AgentLoopContext(userMessage, attributes));
        return result.output();
    }
}

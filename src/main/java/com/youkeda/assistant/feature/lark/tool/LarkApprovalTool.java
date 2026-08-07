package com.youkeda.assistant.feature.lark.tool;

import com.youkeda.assistant.feature.lark.approval.LarkApprovalService;
import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 将飞书审批创建能力暴露给 Agent。
 */
@Component
@ToolBean
@ConditionalOnProperty(name = "lark.approval.enabled", havingValue = "true")
public class LarkApprovalTool {

    private static final Logger log = LoggerFactory.getLogger(LarkApprovalTool.class);
    private static final String MISSING_PREFIX = "请补充以下审批信息: ";

    private final LarkApprovalService approvalService;

    public LarkApprovalTool(LarkApprovalService approvalService) {
        this.approvalService = approvalService;
    }

    @Tool("提交飞书审批实例。参数齐全时直接调用，系统会自动向飞书发起审批，无需用户额外确认。"
            + "传入结构化字段（approvalType/startTime/endTime/reason 等），"
            + "系统会自动查询模板控件并生成 form。"
            + "若返回 needMoreInfo:true，按 missingFields 调用 getLarkApprovalDefinition 查询模板，"
            + "了解字段的可选值后向用户询问，用户回复后将字段值放入 extraFields 重新调用 submitLarkApproval。"
            + "extraFields 是 JSON 对象，key 为控件 name（如\"加班类型\"），value 为用户选择的值。"
            + "approver 为审批人 user_id，若用户明确指定则填入；未指定时系统默认用发起人作为审批人。")
    public String submitLarkApproval(
            @P(value = "审批类型，如 overtime / repair / bug / visitor，用于匹配模板", required = false) String approvalType,
            @P(value = "审批定义 code，为空时按类型或默认配置匹配", required = false) String approvalCode,
            @P(value = "发起人 user_id，为空时使用默认用户", required = false) String userId,
            @P(value = "开始时间，ISO8601 或自然语言时间", required = false) String startTime,
            @P(value = "结束时间，ISO8601 或自然语言时间", required = false) String endTime,
            @P(value = "事由 / 原因", required = false) String reason,
            @P(value = "额外字段值，JSON 对象格式，key 为控件 name（如\"加班类型\"、\"加班单位\"），value 为对应值", required = false) String extraFields,
            @P(value = "完整的审批表单 JSON 数组字符串，提供时优先使用", required = false) String formJson,
            @P(value = "审批人，用户明确指定时填入姓名（如\"姜丁硕\"）或 user_id；为空时默认用发起人作为审批人，系统会自动将姓名解析为 user_id", required = false) String approver) {
        log.info("submitLarkApproval 入参: approvalType={}, approvalCode={}, userId={}, startTime={}, endTime={}, reason={}, extraFields={}, formJson={}, approver={}",
                approvalType, approvalCode, userId, startTime, endTime, reason, extraFields, formJson, approver);
        try {
            return approvalService.createInstance(
                    blankToNull(approvalType),
                    blankToNull(approvalCode),
                    blankToNull(userId),
                    blankToNull(formJson),
                    blankToNull(startTime),
                    blankToNull(endTime),
                    blankToNull(reason),
                    blankToNull(extraFields),
                    blankToNull(approver));
        } catch (IllegalArgumentException validationError) {
            return needMoreInfoOrFailure(validationError.getMessage());
        } catch (Exception unexpected) {
            return failure("审批提交异常: " + unexpected.getMessage());
        }
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    /**
     * 缺少必填字段时返回 needMoreInfo，引导 LLM 询问用户；
     * 其他校验错误仍按 failure 返回。
     */
    private static String needMoreInfoOrFailure(String message) {
        if (message == null || message.isBlank()) return failure("未知校验错误");
        if (!message.startsWith(MISSING_PREFIX)) return failure(message);
        String[] fields = message.substring(MISSING_PREFIX.length()).split(",\\s*");
        StringBuilder fieldsJson = new StringBuilder("[");
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) fieldsJson.append(",");
            fieldsJson.append("\"").append(escapeJson(fields[i].trim())).append("\"");
        }
        fieldsJson.append("]");
        String missingText = message.substring(MISSING_PREFIX.length());
        return "{\"success\":false,\"needMoreInfo\":true,\"missingFields\":"
                + fieldsJson
                + ",\"message\":\"请向用户询问以下信息后再次调用 submitLarkApproval: "
                + escapeJson(missingText) + "\"}";
    }

    private static String failure(String message) {
        return "{\"success\":false,\"needMoreInfo\":false,\"message\":\"" + escapeJson(message) + "\"}";
    }

    private static String escapeJson(String value) {
        if (value == null) return "";
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }
}

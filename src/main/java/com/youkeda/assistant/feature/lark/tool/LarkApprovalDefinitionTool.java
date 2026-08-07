package com.youkeda.assistant.feature.lark.tool;

import com.youkeda.assistant.feature.lark.approval.LarkApprovalDefinitionService;
import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 将飞书审批定义查询能力暴露给 Agent。
 */
@Component
@ToolBean
@ConditionalOnProperty(name = "lark.approval.enabled", havingValue = "true")
public class LarkApprovalDefinitionTool {

    private final LarkApprovalDefinitionService definitionService;

    public LarkApprovalDefinitionTool(LarkApprovalDefinitionService definitionService) {
        this.definitionService = definitionService;
    }

    @Tool("查询飞书审批模板的表单控件信息，包括控件 id、名称、类型、是否必填和可选项。"
            + "用于在 submitLarkApproval 返回 needMoreInfo 时查询模板，"
            + "了解缺失字段的可选值后向用户简短询问。"
            + "approvalType 和 approvalCode 至少传一个，优先传 approvalType。")
    public String getLarkApprovalDefinition(
            @P(value = "审批类型：leave / overtime / expense，优先使用", required = false) String approvalType,
            @P(value = "审批定义 code，approvalType 为空时使用", required = false) String approvalCode) {
        String result = definitionService.getDefinition(approvalType, approvalCode);
        if (result != null && result.contains("\"success\":false")) {
            throw new IllegalStateException("审批模板查询失败: " + result);
        }
        return result;
    }
}

package com.youkeda.assistant.feature.lark.approval;

import com.youkeda.assistant.platform.skill.Skill;
import com.youkeda.assistant.platform.skill.SkillPolicy;
import com.youkeda.assistant.platform.tool.runtime.AgentToolAllowlistCatalog;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * 飞书审批助手 Skill：自然语言提取信息后提交审批。
 */
@Component
@ConditionalOnProperty(name = "lark.approval.enabled", havingValue = "true")
public final class LarkApprovalSkill implements Skill {

    private static final Logger log = LoggerFactory.getLogger(LarkApprovalSkill.class);

    @PostConstruct
    public void init() {
        log.info("✅ LarkApprovalSkill 已加载，绑定工具={}", getBoundTools());
    }

    @Override
    public String getName() {
        return "lark-approval";
    }

    @Override
    public String getDescription() {
        return "飞书审批创建助手";
    }

    @Override
    public List<String> getBoundTools() {
        return List.of("submitLarkApproval", "getLarkApprovalDefinition");
    }

    @Override
    public List<String> getTriggerKeywords() {
        return List.of("审批", "提审批", "加班", "报销", "报修", "bug反馈", "申请");
    }

    @Override
    public Set<String> supportedAgentIds() {
        return Set.of(AgentToolAllowlistCatalog.CHAT_AGENT);
    }

    @Override
    public int getPriority() {
        return 80;
    }

    @Override
    public SkillPolicy policy() {
        return new SkillPolicy(true, true, getPriority());
    }

    @Override
    public Set<String> sensitiveToolNames() {
        // 不将 submitLarkApproval 标记为敏感工具：
        // 参数齐全后直接发送，避免确认环节因 LLM 不调工具而导致流程中断。
        // 幂等性由 LarkApprovalService 的 uuid + 表单校验保证。
        return Set.of();
    }

    @Override
    public String getPromptSegment() {
        return """
            ## 飞书审批提交流程
            1. 仅当用户明确请求创建审批、加班、报销、报修、bug 反馈等时执行本流程。
            2. 各审批类型的必填字段：
               - 加班(overtime)：开始时间、结束时间、原因
               - 报销(expense)：报销事由、费用明细（内容、日期、金额）
               - 物品报修(repair)：物品名称、物品位置、故障描述
               - BUG反馈(bug)：项目名称、项目负责人、BUG 概述
            3. **第一遍就必须检查上述必填字段**。缺少任意一项时，先向用户询问补齐，禁止调用 submitLarkApproval。
               询问时一次性列出所有缺失字段，不要逐个询问。
            4. **【强制】必填字段全部齐全后，必须调用 submitLarkApproval 工具提交审批**，
               不得直接生成文本回复、不得生成审批草稿文本、不得引导用户手动操作。
               调用 submitLarkApproval 时传入结构化字段：
               - approvalType: overtime / expense / repair / bug
               - startTime: 开始时间，尽量用 ISO8601 格式；若是自然语言（如今早、明天下午三点），先调用 parseNaturalDateTime 解析
               - endTime: 结束时间，尽量用 ISO8601 格式；若是自然语言，先调用 parseNaturalDateTime 解析
               - reason: 事由 / 故障描述 / BUG 概述 / 报销事由
               - approver: 审批人，用户明确指定时填入姓名（如"姜丁硕"）或 user_id；未指定时留空，系统默认用发起人作为审批人
               只要信息齐全就调用工具，**严禁**直接返回"已为您整理好审批信息"之类的文本而不调用工具。
            5. 参数齐全后调用 submitLarkApproval 工具会**直接向飞书提交审批**，不需要用户额外确认。
               调用后根据返回结果回复用户即可。
            6. 系统会自动查询审批模板控件并生成正确的 form，不需要你手动拼接 formJson。
               当返回 needMoreInfo:true 且 missingFields 包含你不认识的字段（如"加班类型"、"加班单位"、
               "加班规则"等模板特有字段）时，**调用 getLarkApprovalDefinition 查询模板**：
               - 传入 approvalType（overtime / expense / repair / bug）或 approvalCode
               - 工具返回控件列表，包含每个控件的 id、name、type、required 和选项
               - 根据返回的控件 name 和选项值，向用户简短询问（如"加班类型可选：A/B/C，请选择"）
               - 也可以根据控件类型自动选择合理默认值（如 radioV2 选第一个选项）
               **不要让用户确认字段名拼写或字段类型**，这些由模板查询决定。
            7. 区分 submitLarkApproval 的返回结果：
               - 当返回 {"success":false,"needMoreInfo":true,"missingFields":[...]} 时：
                 表示模板还有少量扩展字段需要确认。先调用 getLarkApprovalDefinition 查询模板，
                 根据返回的控件信息向用户简短询问缺失字段值，补齐后再次调用 submitLarkApproval。
                 **补齐字段时使用 extraFields 参数**（JSON 对象，key 为控件 name，value 为用户选择的值），
                 不要把字段值塞进 reason。
                 **contact 控件（如"项目负责人"）的姓名值也放入 extraFields**，系统会自动解析为 user_id。
               - 当返回 {"success":false,"needMoreInfo":false,...} 时：
                 表示遇到真实失败（如缺少审批定义 code、飞书权限不足、网络异常等），
                 才停止重试并告诉用户前往飞书客户端手动操作。
               - 当返回 {"success":true,...} 时：告知用户审批已提交成功，并附带 instanceCode。
            8. 即使历史对话中曾经失败过，只要本次请求信息完整，就必须调用 submitLarkApproval，
               不得基于历史失败记录预判断失败或引导用户手动操作。
            9. submitLarkApproval 的 approvalType 会匹配配置中的模板 code：
               - overtime → lark.approval.template.overtime
               - expense → lark.approval.template.expense
               - repair → lark.approval.template.repair
               - bug → lark.approval.template.bug
            10. 你具备调用飞书 API 提交审批的能力，**不要告诉用户"无法直接操作飞书"或"请在飞书客户端手动操作"**，
                除非 submitLarkApproval 返回 needMoreInfo:false 的真实失败。
            11. 回复要简洁。不要在用户没问的情况下解释字段名、字段类型、模板结构等技术细节。
                询问缺失字段时一句话即可，不要列冗长清单。
            12. extraFields 示例：用户回答"加班类型选项目加班"后，
                调用 submitLarkApproval(extraFields="{\"加班类型\":\"项目加班\"}")。
                多个字段时用逗号分隔："{\"加班类型\":\"项目加班\",\"加班单位\":\"智荷\"}"。
            13. **审批人/项目负责人姓名处理**：用户用自然语言指定审批人或项目负责人时（如"审批人是姜丁硕"），
                - 填入 approver 参数（用于审批人节点）
                - 同时把姓名放入 extraFields 对应控件（如"项目负责人":"姜丁硕"，用于 contact 控件）
                系统会自动调用飞书通讯录将姓名解析为 user_id；解析失败时回退到发起人。
                不要主动询问用户 user_id，姓名足够。
            """;
    }
}

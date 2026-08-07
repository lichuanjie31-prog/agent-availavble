package com.youkeda.assistant.feature.lark.approval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.feature.lark.common.LarkApiClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * 验证 LarkApprovalService 构建的加班审批表单格式符合飞书 API 要求。
 * 重点验证 workGroup value 为 [{id, type, value}, ...] 数组格式，
 * fieldList value 为 [[{id, type, value}, ...]] 二维数组格式。
 */
class LarkApprovalServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private LarkApiClient apiClient;
    private LarkApprovalProperties properties;
    private LarkApprovalDefinitionService definitionService;
    private LarkUserResolverService userResolverService;
    private LarkApprovalService service;

    @BeforeEach
    void setUp() {
        apiClient = mock(LarkApiClient.class);
        definitionService = mock(LarkApprovalDefinitionService.class);
        properties = new LarkApprovalProperties();
        properties.setEnabled(true);
        properties.setDefaultUserId("45422219");
        properties.setUserIdType("user_id");
        properties.setTemplate(Map.of(
                "overtime", "41787905-FBC9-4D2D-B350-DE80487F798D",
                "repair", "831FC582-AC94-4790-8497-11AD98DA2D2A",
                "bug", "3BA68484-A615-4AFD-A535-E27F99B6F24F",
                "visitor", "76EFE1C9-23F3-4C16-8313-FD2D5E9866A7"));
        // 使用真实 LarkUserResolverService 实例：未配置 larkCliPath 时
        // 入参为 user_id（数字/ou_ 前缀）原样返回，入参为姓名返回 null。
        // 测试场景均用 user_id，与生产行为一致。
        userResolverService = new LarkUserResolverService(properties, objectMapper);
        service = new LarkApprovalService(apiClient, properties, definitionService,
                userResolverService, objectMapper);
    }

    /**
     * 验证物品报修审批表单：全部是简单字段（input/textarea/date）。
     * 字段：物品名称(input,必填)、物品位置(input,必填)、故障描述(textarea,必填)、
     *       报修日期(date,非必填)、附件(attachmentV2,非必填,跳过)
     * 用户消息示例："飞书帮我提交物品报修，物品名称是打印机，物品位置是3楼办公区，故障描述是无法打印"
     */
    @Test
    void buildsRepairFormSuccessfully() throws Exception {
        List<JsonNode> controls = new ArrayList<>();
        controls.add(objectMapper.readTree("""
            {"id":"widget15995483157460001","name":"物品名称","type":"input","required":true}
            """));
        controls.add(objectMapper.readTree("""
            {"id":"widget15995481851320001","name":"物品位置","type":"input","required":true}
            """));
        controls.add(objectMapper.readTree("""
            {"id":"widget15995481969170001","name":"故障描述","type":"textarea","required":true}
            """));
        controls.add(objectMapper.readTree("""
            {"id":"widget15995482521390001","name":"报修日期","type":"date","required":false,
             "option":{"dateCheckEnd":0,"dateCheckStart":0,"dateCheckType":0}}
            """));
        controls.add(objectMapper.readTree("""
            {"id":"widget15995482711680001","name":"附件","type":"attachmentV2","required":false}
            """));
        when(definitionService.getRawControls(anyString())).thenReturn(controls);
        when(apiClient.post(anyString(), any(), anyMap()))
                .thenReturn("{\"code\":0,\"data\":{\"instance_code\":\"REPAIR-INSTANCE\"}}");

        // 模拟 LLM 调用：approvalType=repair, reason=故障描述, extraFields 包含物品名称和物品位置
        String extraFields = "{\"物品名称\":\"打印机\",\"物品位置\":\"3楼办公区\"}";
        String result = service.createInstance(
                "repair", null, "45422219", null,
                null, null,
                "无法打印", extraFields, null);

        assertTrue(result.contains("\"success\":true"), "物品报修应返回 success:true，实际: " + result);
        assertTrue(result.contains("instanceCode"), "应包含 instanceCode，实际: " + result);
    }

    /**
     * 验证 BUG 反馈审批表单：含 contact 和 department 控件。
     * 字段：项目名称(input,必填)、项目主管部门(department,非必填)、
     *       项目负责人(contact,必填)、BUG概述(textarea,必填)、
     *       图片(image,非必填,跳过)、附件(attachmentV2,非必填,跳过)
     * 用户消息示例："飞书帮我提交BUG反馈，项目名称是ai-agent-hub，BUG概述是登录失败"
     */
    @Test
    void buildsBugReportFormSuccessfully() throws Exception {
        List<JsonNode> controls = new ArrayList<>();
        controls.add(objectMapper.readTree("""
            {"id":"widget16487194737320001","name":"项目名称","type":"input","required":true}
            """));
        controls.add(objectMapper.readTree("""
            {"id":"widget16487194826770001","name":"项目主管部门","type":"department","required":false,
             "option":{"displayPath":false,"multi":false}}
            """));
        controls.add(objectMapper.readTree("""
            {"id":"widget16487194907220001","name":"项目负责人","type":"contact","required":true,
             "option":{"ignore":false,"multi":false,"range":[1]}}
            """));
        controls.add(objectMapper.readTree("""
            {"id":"widget16487195633330001","name":"BUG 概述","type":"textarea","required":true}
            """));
        controls.add(objectMapper.readTree("""
            {"id":"widget16487195984570001","name":"图片","type":"image","required":false}
            """));
        controls.add(objectMapper.readTree("""
            {"id":"widget16487196019070001","name":"附件","type":"attachmentV2","required":false}
            """));
        when(definitionService.getRawControls(anyString())).thenReturn(controls);

        java.util.Map<String, Object> capturedRequest = new java.util.HashMap<>();
        when(apiClient.post(anyString(), any(), anyMap())).thenAnswer(invocation -> {
            capturedRequest.putAll((java.util.Map<String, Object>) invocation.getArgument(1));
            return "{\"code\":0,\"data\":{\"instance_code\":\"BUG-INSTANCE\"}}";
        });

        // 模拟 LLM 调用：approvalType=bug, userId=45422219（作为项目负责人）, reason=BUG概述
        // extraFields 包含项目名称
        String extraFields = "{\"项目名称\":\"ai-agent-hub\"}";
        String result = service.createInstance(
                "bug", null, "45422219", null,
                null, null,
                "登录失败", extraFields, null);

        assertTrue(result.contains("\"success\":true"), "BUG反馈应返回 success:true，实际: " + result);

        // 验证项目负责人（contact）控件值是数组格式 ["userId"]
        String formStr = (String) capturedRequest.get("form");
        assertNotNull(formStr);
        assertTrue(formStr.contains("\"value\":[\"45422219\"]"),
                "contact 控件值应为 [\"45422219\"]，实际: " + formStr);
    }

    /**
     * 验证外来人员信息登记审批表单：含 input/number/textarea/dateInterval 控件。
     * 字段：人员姓名(input,必填)、手机号(number,必填)、事由(textarea,非必填)、
     *       DateInterval(dateInterval,必填,子项:预计进入时间/预计离开时间/时长)、
     *       备注(textarea,非必填)
     * 用户消息示例："飞书帮我登记外来人员，人员姓名是张三，手机号是13800138000，预计进入时间是今天9点，预计离开时间是今天17点"
     */
    @Test
    void buildsVisitorFormSuccessfully() throws Exception {
        List<JsonNode> controls = new ArrayList<>();
        controls.add(objectMapper.readTree("""
            {"id":"widget16487997138320001","name":"人员姓名","type":"input","required":true}
            """));
        controls.add(objectMapper.readTree("""
            {"id":"widget16487997239010001","name":"手机号","type":"input","required":true}
            """));
        controls.add(objectMapper.readTree("""
            {"id":"widget16487998042250001","name":"事由","type":"textarea","required":false}
            """));
        controls.add(objectMapper.readTree("""
            {"id":"widget16488005220210001","name":"DateInterval","type":"dateInterval","required":true,
             "option":{"dateCheckEnd":0,"dateCheckStart":0,"dateCheckType":0,
                       "end":"预计离开时间","interval":"时长","intervalAllowModify":false,
                       "start":"预计进入时间"},
             "value":"YYYY-MM-DD hh:mm"}
            """));
        controls.add(objectMapper.readTree("""
            {"id":"widget16488005515050001","name":"备注","type":"textarea","required":false}
            """));
        when(definitionService.getRawControls(anyString())).thenReturn(controls);

        java.util.Map<String, Object> capturedRequest = new java.util.HashMap<>();
        when(apiClient.post(anyString(), any(), anyMap())).thenAnswer(invocation -> {
            capturedRequest.putAll((java.util.Map<String, Object>) invocation.getArgument(1));
            return "{\"code\":0,\"data\":{\"instance_code\":\"VISITOR-INSTANCE\"}}";
        });

        // 模拟 LLM 调用：approvalType=visitor,
        // startTime=预计进入时间, endTime=预计离开时间,
        // extraFields 包含人员姓名和手机号
        String extraFields = "{\"人员姓名\":\"代逸凡\",\"手机号\":\"15327678946\",\"事由\":\"来交流学习\"}";
        String result = service.createInstance(
                "visitor", null, "45422219", null,
                "今天16:00", "今天18:00",
                null, extraFields, null);

        assertTrue(result.contains("\"success\":true"), "外来人员登记应返回 success:true，实际: " + result);

        // 验证表单结构
        String formStr = (String) capturedRequest.get("form");
        assertNotNull(formStr);
        JsonNode form = objectMapper.readTree(formStr);

        boolean hasPhone = false;
        boolean hasDateInterval = false;
        for (JsonNode item : form) {
            String itemId = item.path("id").asText();
            // 手机号 input 控件应从 extraFields 取值（字符串 "15327678946"）
            if ("widget16487997239010001".equals(itemId)) {
                hasPhone = true;
                String phoneStr = item.path("value").asText();
                assertEquals("15327678946", phoneStr,
                        "手机号应为 15327678946，实际: " + phoneStr);
            }
            // dateInterval 控件应包含 start/end/interval
            if ("widget16488005220210001".equals(itemId)) {
                hasDateInterval = true;
                JsonNode value = item.path("value");
                String start = value.path("start").asText();
                String end = value.path("end").asText();
                double interval = value.path("interval").asDouble();
                assertTrue(start.contains("16:00:00"),
                        "start 应为 16:00:00，实际: " + start);
                assertTrue(end.contains("18:00:00"),
                        "end 应为 18:00:00，实际: " + end);
                // interval 单位为天，不足 1 天按 1 天算（calculateIntervalDays 既有逻辑）
                assertTrue(interval >= 1.0,
                        "interval 应大于等于 1 天，实际: " + interval);
            }
        }
        assertTrue(hasPhone, "表单应包含手机号控件");
        assertTrue(hasDateInterval, "表单应包含 DateInterval 控件");
    }

    /**
     * 验证审批人节点填充逻辑：
     * - 模板 node_list 含 need_approver=true 的审批节点
     * - 用户指定 approver 时用 approver 填充 node_approver_user_id_list
     * - 未指定 approver 时用发起人作为默认审批人
     * 飞书 API 格式：[{"key":"node_id","value":["user_id"]}]
     */
    @Test
    void fillsApproverNodesWhenNeedApprover() throws Exception {
        // 模拟简单控件（input）
        List<JsonNode> controls = new ArrayList<>();
        controls.add(objectMapper.readTree("""
            {"id":"widget16600000000000001","name":"测试字段","type":"input","required":true}
            """));
        when(definitionService.getRawControls(anyString())).thenReturn(controls);

        // 模拟 node_list 含 1 个 need_approver=true 的审批节点
        List<JsonNode> approverNodes = new ArrayList<>();
        approverNodes.add(objectMapper.readTree("""
            {"node_id":"c077714496b9c497ab226d7093730ab4","name":"审批","need_approver":true}
            """));
        when(definitionService.getApprovers(anyString())).thenReturn(approverNodes);

        java.util.Map<String, Object> capturedRequest = new java.util.HashMap<>();
        when(apiClient.post(anyString(), any(), anyMap())).thenAnswer(invocation -> {
            capturedRequest.putAll((java.util.Map<String, Object>) invocation.getArgument(1));
            return "{\"code\":0,\"data\":{\"instance_code\":\"APPROVER-INSTANCE\"}}";
        });

        // 场景1: 用户明确指定审批人 "99999999"
        service.createInstance(
                "visitor", null, "45422219", null,
                null, null,
                null, "{\"测试字段\":\"值\"}", "99999999");

        Object approverList = capturedRequest.get("node_approver_user_id_list");
        assertNotNull(approverList, "应填充 node_approver_user_id_list");
        String approverListStr = approverList.toString();
        assertTrue(approverListStr.contains("99999999"),
                "应使用用户指定的审批人 99999999，实际: " + approverListStr);
        assertTrue(approverListStr.contains("c077714496b9c497ab226d7093730ab4"),
                "应包含节点 id，实际: " + approverListStr);

        // 场景2: 未指定审批人，用发起人 45422219 作为默认
        capturedRequest.clear();
        service.createInstance(
                "visitor", null, "45422219", null,
                null, null,
                null, "{\"测试字段\":\"值\"}", null);

        Object approverList2 = capturedRequest.get("node_approver_user_id_list");
        assertNotNull(approverList2, "应填充 node_approver_user_id_list");
        String approverListStr2 = approverList2.toString();
        assertTrue(approverListStr2.contains("45422219"),
                "未指定审批人时应默认用发起人 45422219，实际: " + approverListStr2);
    }

    /**
     * 验证加班审批 workGroup 表单格式：value 为 [{id, type, value}, ...] 数组。
     * 模拟 LLM 调用 submitLarkApproval 时传入的参数和 extraFields。
     */
    @Test
    void buildsOvertimeFormAsGroupArray() throws Exception {
        // 模拟 getRawControls 返回加班模板控件结构（与飞书 API 实际返回一致）
        List<JsonNode> controls = new ArrayList<>();
        controls.add(objectMapper.readTree("""
            {
              "id": "widgetWorkGroup",
              "name": "加班",
              "type": "workGroup",
              "required": false,
              "value": [
                {"id":"widgetWorkGroupType","name":"加班类型","type":"radioV2","required":true,"option":[]},
                {"id":"widgetWorkGroupStartTime","name":"开始时间","type":"date","required":true},
                {"id":"widgetWorkGroupEndTime","name":"结束时间","type":"date","required":true},
                {"id":"widgetWorkGroupInterval","name":"加班时长","type":"number","required":true},
                {"id":"widgetWorkGroupReason","name":"加班事由","type":"textarea","required":true},
                {"id":"widgetWorkGroupUnit","name":"加班单位","type":"radioV2","required":true,
                 "option":[{"value":"HOUR","text":"小时"},{"value":"DAY","text":"天"},{"value":"MINUTE","text":"分钟"}]},
                {"id":"widgetWorkGroupRule","name":"加班规则","type":"input","required":true},
                {"id":"widgetWorkGroupDetail","name":"加班明细","type":"fieldList","required":true,
                 "children":[
                   {"id":"widgetWorkGroupDetailType","name":"加班类型","type":"radioV2","required":true,
                    "option":[{"value":"LEAVE","text":"调休假"},{"value":"PAY","text":"加班费"},{"value":"NONE","text":"无"}]},
                   {"id":"widgetWorkGroupDetailStartTime","name":"开始时间","type":"date","required":true},
                   {"id":"widgetWorkGroupDetailEndTime","name":"结束时间","type":"date","required":true},
                   {"id":"widgetWorkGroupDetailInterval","name":"加班时长","type":"radioV2","required":true,"option":[]},
                   {"id":"widgetWorkGroupDetailCategory","name":"日期类型","type":"radioV2","required":true,
                    "option":[{"value":"0","text":"无"},{"value":"1","text":"工作日"},{"value":"2","text":"休息日"},{"value":"3","text":"节假日"}]}
                 ]},
                {"id":"widgetWorkGroupOvertimeWorkers","name":"加班人","type":"contact","required":false}
              ]
            }
            """));
        when(definitionService.getRawControls(anyString())).thenReturn(controls);
        when(apiClient.post(anyString(), any(), anyMap()))
                .thenReturn("{\"code\":0,\"data\":{\"instance_code\":\"TEST-INSTANCE-CODE\"}}");

        // 模拟 LLM 传入的参数（与微信 bot 流程中 LLM 调用工具时的参数一致）
        // extraFields 模拟 LLM 查询模板后填入的字段值
        String extraFields = "{\"加班类型\":\"项目加班\",\"加班规则\":\"工作日加班\"}";

        // 调用 service
        String result = service.createInstance(
                "overtime", null, "45422219", null,
                "今天19:00", "今天21:00",
                "加班改bug", extraFields, null);

        // 验证调用了飞书创建实例 API
        verify(apiClient).post(eq("/open-apis/approval/v4/instances"), any(), anyMap());

        // 验证返回成功
        assertTrue(result.contains("\"success\":true"), "应返回 success:true，实际: " + result);
        assertTrue(result.contains("instanceCode"), "应包含 instanceCode，实际: " + result);
    }

    /**
     * 验证 form 参数是字符串化的 JSON 数组，且 workGroup 的 value 是数组格式。
     */
    @Test
    void groupValueShouldBeArrayNotObject() throws Exception {
        List<JsonNode> controls = new ArrayList<>();
        controls.add(objectMapper.readTree("""
            {
              "id":"widgetWorkGroup","name":"加班","type":"workGroup","required":false,
              "value":[
                {"id":"widgetWorkGroupType","name":"加班类型","type":"radioV2","required":true,"option":[]},
                {"id":"widgetWorkGroupStartTime","name":"开始时间","type":"date","required":true},
                {"id":"widgetWorkGroupEndTime","name":"结束时间","type":"date","required":true},
                {"id":"widgetWorkGroupInterval","name":"加班时长","type":"number","required":true},
                {"id":"widgetWorkGroupReason","name":"加班事由","type":"textarea","required":true},
                {"id":"widgetWorkGroupUnit","name":"加班单位","type":"radioV2","required":true,
                 "option":[{"value":"HOUR","text":"小时"}]},
                {"id":"widgetWorkGroupRule","name":"加班规则","type":"input","required":true},
                {"id":"widgetWorkGroupDetail","name":"加班明细","type":"fieldList","required":true,
                 "children":[
                   {"id":"widgetWorkGroupDetailType","name":"加班类型","type":"radioV2","required":true,
                    "option":[{"value":"PAY","text":"加班费"}]},
                   {"id":"widgetWorkGroupDetailStartTime","name":"开始时间","type":"date","required":true},
                   {"id":"widgetWorkGroupDetailEndTime","name":"结束时间","type":"date","required":true},
                   {"id":"widgetWorkGroupDetailInterval","name":"加班时长","type":"radioV2","required":true,"option":[]},
                   {"id":"widgetWorkGroupDetailCategory","name":"日期类型","type":"radioV2","required":true,
                    "option":[{"value":"1","text":"工作日"}]}
                 ]},
                {"id":"widgetWorkGroupOvertimeWorkers","name":"加班人","type":"contact","required":false}
              ]
            }
            """));
        when(definitionService.getRawControls(anyString())).thenReturn(controls);

        // 捕获传给 apiClient.post 的 request 参数
        java.util.Map<String, Object> capturedRequest = new java.util.HashMap<>();
        when(apiClient.post(anyString(), any(), anyMap())).thenAnswer(invocation -> {
            capturedRequest.putAll((java.util.Map<String, Object>) invocation.getArgument(1));
            // 返回成功响应
            return "{\"code\":0,\"data\":{\"instance_code\":\"TEST-INSTANCE-CODE\"}}";
        });

        service.createInstance(
                "overtime", null, "45422219", null,
                "今天19:00", "今天21:00",
                "加班改bug",
                "{\"加班类型\":\"项目加班\",\"加班规则\":\"工作日加班\"}",
                null);

        String formStr = (String) capturedRequest.get("form");
        assertNotNull(formStr, "form 参数不应为 null");

        JsonNode form = objectMapper.readTree(formStr);
        assertTrue(form.isArray(), "form 应为数组");
        assertEquals(1, form.size(), "应只有 1 个 workGroup 控件");

        JsonNode workGroup = form.get(0);
        assertEquals("widgetWorkGroup", workGroup.path("id").asText());
        assertEquals("workGroup", workGroup.path("type").asText());

        JsonNode groupValue = workGroup.path("value");
        assertTrue(groupValue.isArray(), "workGroup value 必须是数组（飞书 API 要求），实际类型: " + groupValue.getNodeType());

        // 验证每个子控件元素都有 id, type, value 三个字段
        for (JsonNode child : groupValue) {
            assertTrue(child.has("id"), "子控件缺少 id 字段: " + child);
            assertTrue(child.has("type"), "子控件缺少 type 字段: " + child);
            assertTrue(child.has("value"), "子控件缺少 value 字段: " + child);
        }

        // 验证 fieldList 子控件的 value 是二维数组
        for (JsonNode child : groupValue) {
            if ("fieldList".equals(child.path("type").asText())) {
                JsonNode flValue = child.path("value");
                assertTrue(flValue.isArray(), "fieldList value 应为数组");
                assertEquals(1, flValue.size(), "fieldList 应有 1 行记录");
                JsonNode row = flValue.get(0);
                assertTrue(row.isArray(), "fieldList 第一维应为数组（二维数组结构）");
                for (JsonNode cell : row) {
                    assertTrue(cell.has("id"), "fieldList 单元格缺少 id");
                    assertTrue(cell.has("type"), "fieldList 单元格缺少 type");
                    assertTrue(cell.has("value"), "fieldList 单元格缺少 value");
                }
            }
        }
    }
}

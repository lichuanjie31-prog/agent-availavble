package com.youkeda.assistant.feature.lark.approval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.youkeda.assistant.feature.chat.tool.datetime.NaturalDateParser;
import com.youkeda.assistant.feature.lark.common.LarkApiClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 飞书审批实例创建服务。
 */
@Service
public class LarkApprovalService {

    private static final Logger log = LoggerFactory.getLogger(LarkApprovalService.class);
    private static final String CREATE_INSTANCE_PATH = "/open-apis/approval/v4/instances";
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter
            .ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.CHINA);

    private final LarkApiClient apiClient;
    private final LarkApprovalProperties properties;
    private final LarkApprovalDefinitionService definitionService;
    private final LarkUserResolverService userResolverService;
    private final ObjectMapper objectMapper;

    public LarkApprovalService(LarkApiClient apiClient,
                               LarkApprovalProperties properties,
                               LarkApprovalDefinitionService definitionService,
                               LarkUserResolverService userResolverService,
                               ObjectMapper objectMapper) {
        this.apiClient = apiClient;
        this.properties = properties;
        this.definitionService = definitionService;
        this.userResolverService = userResolverService;
        this.objectMapper = objectMapper;
    }

    public String createInstance(String approvalType, String approvalCode,
                                  String userId, String formJson,
                                  String startTime, String endTime,
                                  String reason, String extraFields,
                                  String approver) {
        String code = resolveApprovalCode(approvalType, approvalCode);
        String initiator = requireText(userId, properties.getDefaultUserId(), "发起人 user_id");
        Map<String, String> extra = parseExtraFields(extraFields);
        String form = resolveForm(code, formJson, startTime, endTime, reason, initiator, extra);
        validateFormJson(form);
        log.info("审批表单生成结果: approvalCode={}, form={}", code, form);

        Map<String, Object> request = new LinkedHashMap<>();
        request.put("approval_code", code);
        request.put("user_id", initiator);
        request.put("form", form);
        request.put("uuid", UUID.randomUUID().toString());

        // 填充审批人节点：
        // 模板的 node_list 中 need_approver=true 的节点需要发起人指定审批人。
        // 优先级：approver 参数 → extraFields["审批人"] → extraFields["项目负责人"] → initiator
        // 用户用姓名指定（如"姜丁硕"）时，由 LarkUserResolverService 调 lark-cli 解析为 user_id；
        // 解析失败 fallback 到 initiator，避免节点为空导致提交失败。
        // 飞书 API 要求 node_approver_user_id_list 格式：[{"key":"node_id","value":["user_id"]}]
        List<JsonNode> approverNodes = definitionService.getApprovers(code);
        if (!approverNodes.isEmpty()) {
            String approverId = resolveApproverId(approver, extra, initiator);
            ArrayNode nodeApproverList = objectMapper.createArrayNode();
            for (JsonNode node : approverNodes) {
                String nodeId = node.path("node_id").asText("");
                if (nodeId.isBlank()) continue;
                ObjectNode entry = objectMapper.createObjectNode();
                entry.put("key", nodeId);
                ArrayNode value = objectMapper.createArrayNode();
                value.add(approverId);
                entry.set("value", value);
                nodeApproverList.add(entry);
            }
            if (!nodeApproverList.isEmpty()) {
                request.put("node_approver_user_id_list", nodeApproverList);
                log.info("填充审批人节点: approver={}, nodeCount={}",
                        approverId, nodeApproverList.size());
            }
        }

        try {
            String response = apiClient.post(CREATE_INSTANCE_PATH, request,
                    Map.of("user_id_type", properties.getUserIdType()));
            JsonNode data = objectMapper.readTree(response).path("data");
            String instanceCode = data.path("instance_code").asText("");
            log.info("飞书审批实例创建成功: instanceCode={}", instanceCode);
            return "{\"success\":true,\"message\":\"审批已提交\",\"instanceCode\":\""
                    + instanceCode + "\"}";
        } catch (Exception error) {
            log.warn("飞书审批实例创建失败: {}", error.getMessage());
            return "{\"success\":false,\"message\":\""
                    + escapeJson(error.getMessage()) + "\"}";
        }
    }

    /**
     * 解析 extraFields JSON 字符串为 Map<控件name, 字段值>。
     * LLM 通过 getLarkApprovalDefinition 查询到模板字段后，将用户选择的值放在 extraFields 里。
     */
    private Map<String, String> parseExtraFields(String extraFields) {
        if (extraFields == null || extraFields.isBlank()) {
            return Map.of();
        }
        try {
            JsonNode node = objectMapper.readTree(extraFields);
            if (!node.isObject()) return Map.of();
            Map<String, String> result = new LinkedHashMap<>();
            node.fields().forEachRemaining(entry -> {
                String key = entry.getKey();
                JsonNode value = entry.getValue();
                String text = value.isTextual() ? value.asText("") : value.toString();
                if (!text.isBlank()) {
                    result.put(key, text);
                }
            });
            return result;
        } catch (Exception error) {
            log.warn("extraFields 解析失败: {}", error.getMessage());
            return Map.of();
        }
    }

    private String resolveApprovalCode(String approvalType, String explicitCode) {
        // 如果显式传入的 code 不是 overtime/repair/bug 别名，直接使用
        if (explicitCode != null && !explicitCode.isBlank()
                && !isApprovalTypeAlias(explicitCode)) {
            return explicitCode.trim();
        }
        // 否则尝试从 approvalType（或被当作 approvalType 传入的别名 code）解析
        String type = (approvalType != null && !approvalType.isBlank())
                ? approvalType.trim() : explicitCode;
        if (type != null && !type.isBlank()) {
            String resolved = properties.resolveApprovalCode(type);
            if (resolved != null && !resolved.isBlank()) {
                return resolved.trim();
            }
        }
        String fallback = properties.getDefaultApprovalCode();
        if (fallback != null && !fallback.isBlank()) {
            return fallback.trim();
        }
        // 既未传 approvalCode，也无法从 approvalType / defaultApprovalCode 解析到 code，
        // 提示 LLM 询问用户审批类型。MISSING_PREFIX 与 LarkApprovalTool 约定一致。
        throw new IllegalArgumentException("请补充以下审批信息: 审批类型(approvalType)");
    }

    private static boolean isApprovalTypeAlias(String value) {
        if (value == null) return false;
        String lower = value.trim().toLowerCase(Locale.ROOT);
        return "overtime".equals(lower)
                || "repair".equals(lower) || "bug".equals(lower)
                || "visitor".equals(lower);
    }

    private String resolveForm(String approvalCode, String formJson,
                                String startTime, String endTime,
                                String reason, String userId,
                                Map<String, String> extra) {
        // 始终用模板控件构建 form，忽略 LLM 传入的 formJson，
        // 因为 LLM 不知道飞书控件的 id，自行拼接会因 dataKey 非控件 id 而失败。
        List<JsonNode> controls = definitionService.getRawControls(approvalCode);
        if (controls.isEmpty()) {
            throw new IllegalArgumentException("无法获取审批模板控件信息，无法自动构建表单");
        }
        return buildForm(controls, startTime, endTime, reason, userId, extra);
    }

    private String buildForm(List<JsonNode> controls, String startTime,
                              String endTime, String reason,
                              String userId, Map<String, String> extra) {
        ArrayNode form = objectMapper.createArrayNode();
        List<String> missing = new ArrayList<>();
        for (JsonNode control : controls) {
            addFormItems(form, control, startTime, endTime, reason, userId, extra, missing);
        }
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("请补充以下审批信息: " + String.join(", ", missing));
        }
        return form.toString();
    }

    private void addFormItems(ArrayNode form, JsonNode control, String startTime,
                               String endTime, String reason,
                               String userId, Map<String, String> extra, List<String> missing) {
        String type = control.path("type").asText("");
        // 不再扁平化 group 子控件：workGroupV2 等类型必须作为一个整体
        boolean required = control.path("required").asBoolean(false);
        JsonNode value = buildControlValue(control, startTime, endTime, reason, userId, required, extra, missing);
        String name = control.path("name").asText(control.path("id").asText(""));
        if (value == null) {
            if (required) {
                missing.add(name);
            }
            return;
        }
        ObjectNode item = form.addObject();
        item.put("id", control.path("id").asText(""));
        item.put("type", type);
        item.set("value", value);
        log.info("表单条目: id={}, type={}, hasValue={}",
                item.path("id").asText(""), item.path("type").asText(""), true);
    }

    private JsonNode buildControlValue(JsonNode control, String startTime,
                                        String endTime, String reason,
                                        String userId, boolean required,
                                        Map<String, String> extra, List<String> missing) {
        String type = control.path("type").asText("");
        String name = control.path("name").asText("");
        String lowerName = name.toLowerCase(Locale.CHINA);
        log.info("构建控件值: type={}, name={}, required={}, startTime={}, endTime={}, reason={}, extra={}",
                type, name, required, startTime, endTime, reason, extra);

        // 优先从 extraFields 中查找当前控件的值（LLM 查询模板后填入的字段值）。
        // extraFields 作用范围：
        //   1. 带选项的 radioV2/selectV2——必须匹配到预定义选项 value
        //   2. 无选项的 radioV2/selectV2（option 为空数组）——飞书接受任意字符串，直接用
        //   3. 文本控件（input/textarea）——直接用字符串
        // 其他控件（number/date/dateInterval/contact/fieldList/group）不使用 extraFields，
        // 因为它们的 value 有特定结构（数字/对象/数组），直接用字符串会导致飞书校验失败
        // （如 workGroup 内 fieldList 子控件收到字符串而非数组，报 "work group value not map"）。
        String extraValue = extra.get(name);
        if (extraValue != null && !extraValue.isBlank()) {
            if (hasOptions(control)) {
                JsonNode value = matchLeaveOption(control, extraValue);
                if (value != null) {
                    log.info("extraFields 匹配 radioV2/selectV2: name={}, matched=true", name);
                    return value;
                }
                // 匹配失败时不直接返回 null，继续走下方默认逻辑，
                // 让必填控件选第一个选项作默认值（如 fieldList 内的"加班类型"补偿方式）
                log.info("extraFields 匹配 radioV2/selectV2 失败，fallback 到默认逻辑: name={}", name);
            } else if (isRadioOrSelect(type) || isTextInput(type)) {
                // 无选项的 radioV2/selectV2 或文本控件：直接用字符串值
                JsonNode value = objectMapper.valueToTree(extraValue);
                log.info("extraFields 文本/无选项控件值: name={}, type={}", name, type);
                return value;
            }
            // 其他类型控件（number/date/contact/fieldList/group）不使用 extraFields，
            // 继续走下方专门逻辑（避免被错误填入字符串）
            log.info("extraFields 跳过非文本/选项控件: name={}, type={}", name, type);
        }

        if (isDateInterval(type, lowerName)) {
            JsonNode value = buildDateIntervalValue(startTime, endTime);
            log.info("dateInterval 控件值: {}", value);
            return value;
        }
        if (isDate(type, lowerName)) {
            // 优先从 extraFields 获取日期值（LLM 查询模板后填入），
            // 并调用 NaturalDateParser 将自然语言（如"今天"）格式化为 ISO8601
            String dateSource = extra.get(name);
            if (dateSource == null || dateSource.isBlank()) {
                dateSource = isEndDate(lowerName) ? endTime : startTime;
            }
            JsonNode value = buildDateValue(dateSource);
            log.info("date 控件值: {}", value);
            return value;
        }
        // group 控件（workGroup 等）判断必须优先于 isReason：
        // 某些 group 控件的 name 可能包含"说明"等关键词，会被 isReason 误判为 reason 控件，
        // 导致直接用 reason 作 value，跳过 buildGroupValue 的嵌套结构构建。
        // 注意：fieldList 不在此处处理，走下方专门的 isFieldList 分支构建二维数组。
        if (isFlattenGroup(type)) {
            JsonNode value = buildGroupValue(control, startTime, endTime, reason, userId, extra, missing);
            log.info("group 控件值: type={}, value={}", type, value);
            return value;
        }
        if (isReason(lowerName)) {
            JsonNode value = reason == null ? null : objectMapper.valueToTree(reason);
            log.info("reason 控件值: {}", value);
            return value;
        }
        if (hasOptions(control)) {
            // 对于有选项的 radioV2/selectV2 控件：
            // - 优先尝试从 reason 中提取字段值（如"加班类型：调休假"）
            // - 提取到的值尝试匹配选项，匹配成功返回选项 value
            // - 必填控件未匹配时，选第一个选项作默认值
            // - 非必填控件返回 null 跳过
            String resolved = extractFieldFromReason(reason, name);
            if (resolved != null && !resolved.isBlank()) {
                JsonNode matched = matchLeaveOption(control, resolved);
                if (matched != null) {
                    log.info("radioV2/selectV2 从 reason 匹配选项: name={}, value={}", name, matched);
                    return matched;
                }
            }
            if (required) {
                JsonNode options = control.path("option");
                if (!options.isArray()) {
                    options = control.path("options");
                }
                if (options.isArray() && !options.isEmpty()) {
                    JsonNode first = options.get(0);
                    String optionValue = first.path("value").asText(
                            first.path("text").path("zh_cn").asText(
                                    first.path("text").asText("")));
                    if (!optionValue.isBlank()) {
                        JsonNode defaultValue = objectMapper.valueToTree(optionValue);
                        log.info("radioV2/selectV2 必填控件选默认第一个选项: name={}, value={}", name, defaultValue);
                        return defaultValue;
                    }
                }
            }
            log.info("radioV2/selectV2 控件无法填充: name={}", name);
            return null;
        }
        // 无选项的 radioV2/selectV2（option 为空数组）：飞书接受任意字符串
        if (isRadioOrSelect(type)) {
            String textValue = extractFieldFromReason(reason, name);
            if (textValue == null || textValue.isBlank()) {
                if (lowerName.contains("时长") || lowerName.contains("时间")) {
                    JsonNode numberValue = buildNumberValue(control, startTime, endTime, lowerName);
                    if (numberValue != null) {
                        log.info("无选项 radioV2 按时长计算: name={}, value={}", name, numberValue);
                        return numberValue;
                    }
                }
            }
            JsonNode value = (textValue != null && !textValue.isBlank())
                    ? objectMapper.valueToTree(textValue) : null;
            log.info("无选项 radioV2/selectV2 控件值: name={}, value={}", name, value);
            return value;
        }
        if (isNumber(type, lowerName)) {
            // 优先从 extraFields 获取数字值（如手机号、数量等），
            // 取不到再尝试按时长计算（如加班时长）
            String numStr = extra.get(name);
            if (numStr != null && !numStr.isBlank()) {
                try {
                    // 用 BigDecimal 构造 JsonNode，避免 Jackson 对大数字使用科学计数法
                    // （如手机号 15327678946 被序列化为 1.5327678946E10，飞书 API 不接受）
                    java.math.BigDecimal numValue = new java.math.BigDecimal(numStr.trim());
                    JsonNode value = objectMapper.valueToTree(numValue);
                    log.info("number 控件从 extraFields 取值: name={}, value={}", name, numValue);
                    return value;
                } catch (NumberFormatException parseError) {
                    log.info("number 控件 extraFields 值非数字: name={}, value={}", name, numStr);
                }
            }
            JsonNode value = buildNumberValue(control, startTime, endTime, lowerName);
            log.info("number 控件值: {}", value);
            return value;
        }
        if (isTextInput(type)) {
            JsonNode value = buildTextValue(reason, name, lowerName);
            log.info("text 控件值: {}", value);
            return value;
        }
        if (isContact(type)) {
            // 飞书 contact 控件 value 期望数组格式 ["userId"]，
            // 直接用字符串会导致 workGroup 校验失败。
            // 优先从 extraFields 读取姓名（如"项目负责人"），通过 lark-cli 解析为 user_id；
            // 未提供时 fallback 到 initiator，保证必填 contact 控件总有值。
            String contactValue = extra.get(name);
            if (contactValue == null || contactValue.isBlank()) {
                contactValue = userId;
            }
            if (contactValue == null) return null;
            String resolvedId = userResolverService.resolveUserId(contactValue);
            if (resolvedId == null) {
                log.info("contact 控件姓名解析失败，fallback 到发起人: name={}, input={}", name, contactValue);
                resolvedId = userId;
            }
            ArrayNode contactArray = objectMapper.createArrayNode();
            contactArray.add(resolvedId);
            log.info("contact 控件值: name={}, input={}, resolvedId={}", name, contactValue, resolvedId);
            return contactArray;
        }
        if (isDepartment(type)) {
            // department 控件 value 期望数组格式 ["departmentId"]
            // 从 extraFields 获取部门 ID（LLM 查询模板后填入），否则无法填充
            String deptId = extra.get(name);
            if (deptId == null || deptId.isBlank()) {
                log.info("department 控件缺少 extraFields 值: name={}", name);
                return null;
            }
            ArrayNode deptArray = objectMapper.createArrayNode();
            deptArray.add(deptId);
            log.info("department 控件值: {}", deptArray);
            return deptArray;
        }
        if (isFieldList(type)) {
            JsonNode value = buildFieldListValue(control, startTime, endTime, reason, userId, extra, missing);
            log.info("fieldList 控件值: {}", value);
            return value;
        }
        log.info("未匹配已知控件类型，返回 null");
        return null;
    }

    /**
     * 在控件选项中匹配用户提供的值，返回对应的 option value。
     * 用于 extraFields 中传入的 radioV2/selectV2 控件值。
     * 匹配策略：
     * 1. 精确匹配 text/value
     * 2. contains 模糊匹配，仅当唯一命中时采用，避免"项目加班"误匹配"非项目加班"
     * 3. 未匹配返回 null，由调用方按 required 决定是否进入 missing（飞书对 radioV2
     *    value 强校验必须是预定义选项，直接用用户输入会被拒绝）
     */
    private JsonNode matchLeaveOption(JsonNode control, String userInput) {
        JsonNode options = control.path("option");
        if (!options.isArray()) {
            options = control.path("options");
        }
        if (!options.isArray()) return null;
        String lower = userInput.toLowerCase(Locale.CHINA).trim();
        // 1. 精确匹配优先
        for (JsonNode option : options) {
            String text = option.path("text").path("zh_cn").asText(
                    option.path("text").asText(""));
            String value = option.path("value").asText(text);
            if (text.equalsIgnoreCase(userInput) || value.equalsIgnoreCase(userInput)) {
                return objectMapper.valueToTree(value);
            }
        }
        // 2. contains 模糊匹配，仅当唯一命中时采用
        JsonNode fuzzyMatch = null;
        int hitCount = 0;
        for (JsonNode option : options) {
            String text = option.path("text").path("zh_cn").asText(
                    option.path("text").asText(""));
            String value = option.path("value").asText(text);
            String textLower = text.toLowerCase(Locale.CHINA);
            String valueLower = value.toLowerCase(Locale.CHINA);
            if (textLower.contains(lower) || valueLower.contains(lower)) {
                fuzzyMatch = objectMapper.valueToTree(value);
                hitCount++;
            }
        }
        if (hitCount == 1) {
            return fuzzyMatch;
        }
        // 3. 未匹配或歧义匹配（多个命中），返回 null 让调用方处理
        log.info("radioV2/selectV2 选项未匹配或歧义命中: userInput={}, hitCount={}", userInput, hitCount);
        return null;
    }

    private boolean isDateInterval(String type, String lowerName) {
        return "dateInterval".equals(type)
                || ("interval".equals(type) && (lowerName.contains("时间")
                || lowerName.contains("日期") || lowerName.contains("时段")));
    }

    private boolean isDate(String type, String lowerName) {
        return "date".equals(type) && (lowerName.contains("时间")
                || lowerName.contains("日期"));
    }

    /**
     * 判断 date 控件是否应使用 endTime 而非 startTime。
     * 覆盖：结束、截止、终止、离开 等语义（如"预计离开时间"）。
     */
    private boolean isEndDate(String lowerName) {
        return lowerName.contains("结束") || lowerName.contains("截止")
                || lowerName.contains("终止") || lowerName.contains("离开");
    }

    private boolean isReason(String lowerName) {
        return lowerName.contains("事由") || lowerName.contains("原因")
                || lowerName.contains("理由") || lowerName.contains("说明")
                || lowerName.contains("故障描述") || lowerName.contains("bug 概述")
                || lowerName.contains("概述");
    }

    /**
     * 判断控件是否有预定义选项（radioV2/selectV2 等）。
     * 这类控件的 value 通常必须是预定义选项 value 之一，飞书会强校验。
     * 注意：option 为空数组时（如某些模板的"加班类型"控件），飞书接受任意字符串，
     * 此时返回 false 让控件走文本逻辑。
     */
    private boolean hasOptions(JsonNode control) {
        JsonNode options = control.path("option");
        if (!options.isArray()) {
            options = control.path("options");
        }
        return options.isArray() && !options.isEmpty();
    }

    /**
     * 判断控件是否为 radioV2/selectV2 类型（无论是否有选项）。
     * 用于区分"无选项的 radioV2"（接受任意字符串）和普通 input 控件。
     */
    private boolean isRadioOrSelect(String type) {
        return "radioV2".equals(type) || "selectV2".equals(type);
    }

    private boolean isFlattenGroup(String type) {
        return "workGroupV2".equals(type) || "workGroup".equals(type);
    }

    private boolean isGroupControl(String type) {
        return isFlattenGroup(type) || "fieldList".equals(type);
    }

    private boolean isNumber(String type, String lowerName) {
        return "number".equals(type);
    }

    private boolean isTextInput(String type) {
        return "input".equals(type) || "textarea".equals(type);
    }

    private boolean isContact(String type) {
        return "contact".equals(type);
    }

    private boolean isDepartment(String type) {
        return "department".equals(type);
    }

    private boolean isFieldList(String type) {
        return "fieldList".equals(type);
    }

    private JsonNode buildGroupValue(JsonNode control, String startTime,
                                      String endTime, String reason,
                                      String userId, Map<String, String> extra, List<String> missing) {
        String groupType = control.path("type").asText("");

        JsonNode children = findChildren(control);
        if (!children.isArray()) {
            log.info("group 控件未找到子控件: type={}", groupType);
            return objectMapper.createArrayNode();
        }
        // 飞书 group 控件 value 格式：[{id, type, value}, ...] 数组
        ArrayNode value = objectMapper.createArrayNode();
        boolean hasMissingRequired = false;
        for (JsonNode child : children) {
            String childId = child.path("id").asText("");
            if (childId.isBlank()) {
                continue;
            }
            boolean childRequired = child.path("required").asBoolean(false);
            JsonNode childValue = buildControlValue(child, startTime, endTime, reason, userId, childRequired, extra, missing);
            if (childValue != null) {
                ObjectNode item = objectMapper.createObjectNode();
                item.put("id", childId);
                item.put("type", child.path("type").asText(""));
                item.set("value", childValue);
                value.add(item);
                log.info("group 子控件值: childId={}, value={}", childId, childValue);
            } else if (childRequired) {
                String childName = child.path("name").asText(childId);
                missing.add(childName);
                hasMissingRequired = true;
                log.info("group 必填子控件缺失: childId={}, name={}", childId, childName);
            }
        }
        return hasMissingRequired ? null : value;
    }

    private JsonNode buildNumberValue(JsonNode control, String startTime,
                                       String endTime, String lowerName) {
        String start = normalizeDateTime(startTime);
        String end = normalizeDateTime(endTime);
        if (start == null || end == null) {
            return null;
        }
        try {
            Instant startInstant = Instant.from(DATE_TIME_FORMATTER.parse(start));
            Instant endInstant = Instant.from(DATE_TIME_FORMATTER.parse(end));
            long minutes = Duration.between(startInstant, endInstant).toMinutes();
            if (lowerName.contains("小时") || lowerName.contains("hour")) {
                return objectMapper.valueToTree(Math.max(0.5, minutes / 60.0));
            }
            return objectMapper.valueToTree(Math.max(1.0, minutes / 60.0));
        } catch (Exception error) {
            return null;
        }
    }

    private JsonNode buildTextValue(String reason, String controlName, String lowerName) {
        if (reason == null || reason.isBlank()) {
            return null;
        }
        if (isReason(lowerName)) {
            String cleaned = removeFieldAnnotations(reason);
            return objectMapper.valueToTree(cleaned);
        }
        String extracted = extractFieldFromReason(reason, controlName);
        if (extracted != null && !extracted.isBlank()) {
            return objectMapper.valueToTree(extracted);
        }
        // 非事由类 input 控件，无法从 reason 提取时返回 null，由调用方按 required 决定是否跳过
        return null;
    }

    /**
     * 从 reason 文本中按 "字段名：值" 模式提取指定字段的值。
     * 用于 LLM 把加班类型、加班单位等塞进 reason 时的自动解析。
     */
    private String extractFieldFromReason(String reason, String controlName) {
        if (reason == null || reason.isBlank() || controlName == null || controlName.isBlank()) {
            return null;
        }
        String[] separators = {"：", ":", "="};
        for (String sep : separators) {
            int idx = reason.indexOf(controlName + sep);
            if (idx < 0) continue;
            int valueStart = idx + controlName.length() + sep.length();
            int end = findSegmentEnd(reason, valueStart);
            String value = reason.substring(valueStart, end).trim();
            if (!value.isEmpty()) return value;
        }
        return null;
    }

    private static int findSegmentEnd(String text, int start) {
        for (int i = start; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '。' || c == '；' || c == '，' || c == '\n') return i;
        }
        return text.length();
    }

    /**
     * 移除 reason 中已被其他控件提取的 "字段名：值" 片段，保留纯净的事由文本。
     */
    private static String removeFieldAnnotations(String reason) {
        if (reason == null || reason.isBlank()) return reason;
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile(
                "[^。；，\\n]*[：:=][^。；，\\n]*");
        java.util.regex.Matcher matcher = pattern.matcher(reason);
        StringBuilder kept = new StringBuilder();
        int last = 0;
        while (matcher.find()) {
            kept.append(reason, last, matcher.start());
            last = matcher.end();
        }
        kept.append(reason, last, reason.length());
        String result = kept.toString().trim();
        return result.isBlank() ? reason.trim() : result;
    }

    private JsonNode buildFieldListValue(JsonNode control, String startTime, String endTime,
                                          String reason, String userId,
                                          Map<String, String> extra, List<String> missing) {
        JsonNode children = findChildren(control);
        if (!children.isArray()) {
            return objectMapper.createArrayNode();
        }
        // 飞书 fieldList value 格式：[[{id, type, value}, ...]] 二维数组
        ArrayNode row = objectMapper.createArrayNode();
        boolean hasMissingRequired = false;
        for (JsonNode child : children) {
            String childId = child.path("id").asText("");
            if (childId.isBlank()) {
                continue;
            }
            boolean childRequired = child.path("required").asBoolean(false);
            JsonNode childValue = buildControlValue(child, startTime, endTime, reason, userId, childRequired, extra, missing);
            if (childValue != null) {
                ObjectNode item = objectMapper.createObjectNode();
                item.put("id", childId);
                item.put("type", child.path("type").asText(""));
                item.set("value", childValue);
                row.add(item);
            } else if (childRequired) {
                String childName = child.path("name").asText(childId);
                missing.add(childName);
                hasMissingRequired = true;
                log.info("fieldList 必填子控件缺失: childId={}, name={}", childId, childName);
            }
        }
        if (hasMissingRequired) {
            return null;
        }
        ArrayNode value = objectMapper.createArrayNode();
        value.add(row);
        return value;
    }

    private JsonNode findChildren(JsonNode control) {
        JsonNode children = control.path("value");
        if (children.isArray()) {
            return children;
        }
        children = control.path("widget");
        if (children.isArray()) {
            return children;
        }
        children = control.path("subControls");
        if (children.isArray()) {
            return children;
        }
        children = control.path("children");
        if (children.isArray()) {
            return children;
        }
        return control.path("controls");
    }

    private JsonNode buildDateIntervalValue(String startTime, String endTime) {
        String start = normalizeDateTime(startTime);
        String end = normalizeDateTime(endTime);
        if (start == null || end == null) {
            return null;
        }
        ObjectNode value = objectMapper.createObjectNode();
        value.put("start", start);
        value.put("end", end);
        double interval = calculateIntervalDays(start, end);
        value.put("interval", interval > 0 ? interval : 1.0);
        return value;
    }

    private JsonNode buildDateValue(String dateSource) {
        String normalized = normalizeDateTime(dateSource);
        if (normalized == null) {
            return null;
        }
        return objectMapper.valueToTree(normalized);
    }

    private String normalizeDateTime(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        try {
            Instant instant = Instant.parse(trimmed);
            return DATE_TIME_FORMATTER.format(instant.atZone(ZoneId.systemDefault()));
        } catch (DateTimeParseException ignored) {
        }
        try {
            return DATE_TIME_FORMATTER.format(java.time.ZonedDateTime
                    .parse(trimmed, DateTimeFormatter.ISO_DATE_TIME));
        } catch (DateTimeParseException ignored) {
        }
        LocalDateTime parsed = NaturalDateParser.parse(trimmed, LocalDateTime.now(), null);
        if (parsed != null) {
            return DATE_TIME_FORMATTER.format(parsed.atZone(ZoneId.systemDefault()));
        }
        return trimmed;
    }

    private double calculateIntervalDays(String start, String end) {
        try {
            Instant startInstant = Instant.from(DATE_TIME_FORMATTER.parse(start));
            Instant endInstant = Instant.from(DATE_TIME_FORMATTER.parse(end));
            return Math.max(1.0, Duration.between(startInstant, endInstant)
                    .toDays() + 1);
        } catch (Exception error) {
            return 1.0;
        }
    }

    private static String requireText(String value, String fallback, String name) {
        if (value != null && !value.isBlank()) {
            return value.trim();
        }
        if (fallback != null && !fallback.isBlank()) {
            return fallback.trim();
        }
        throw new IllegalArgumentException("缺少" + name);
    }

    /**
     * 解析审批人 user_id，按优先级回退：
     *   approver 参数 → extraFields["审批人"] → extraFields["项目负责人"] → initiator
     * 入参可能是姓名（如"姜丁硕"）或 user_id（数字/ou_ 前缀）。
     * 姓名由 LarkUserResolverService 调 lark-cli 解析；解析失败 fallback 到 initiator，
     * 避免飞书因审批人列表为空拒绝提交。
     */
    private String resolveApproverId(String approver, Map<String, String> extra, String initiator) {
        String candidate = firstNonBlank(approver,
                extra == null ? null : extra.get("审批人"),
                extra == null ? null : extra.get("项目负责人"));
        if (candidate == null || candidate.isBlank()) {
            return initiator;
        }
        String resolved = userResolverService.resolveUserId(candidate);
        if (resolved == null) {
            log.info("审批人姓名解析失败，fallback 到发起人: input={}", candidate);
            return initiator;
        }
        return resolved;
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v.trim();
        }
        return null;
    }

    private void validateFormJson(String form) {
        try {
            JsonNode node = objectMapper.readTree(form);
            if (!node.isArray() || node.isEmpty()) {
                throw new IllegalArgumentException("审批表单内容必须是 JSON 数组");
            }
        } catch (IllegalArgumentException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalArgumentException("审批表单内容不是合法 JSON");
        }
    }

    private static String escapeJson(String value) {
        if (value == null) return "";
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }
}

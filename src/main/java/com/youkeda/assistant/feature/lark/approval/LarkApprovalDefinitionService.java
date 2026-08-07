package com.youkeda.assistant.feature.lark.approval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.feature.lark.common.LarkApiClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 查询飞书审批定义详情，用于获取表单控件 id。
 */
@Service
public class LarkApprovalDefinitionService {

    private static final Logger log = LoggerFactory.getLogger(LarkApprovalDefinitionService.class);
    private static final long CACHE_TTL_MILLIS = 5 * 60 * 1000L;

    private final LarkApiClient apiClient;
    private final LarkApprovalProperties properties;
    private final ObjectMapper objectMapper;
    private final Map<String, DefinitionEntry> definitionCache = new ConcurrentHashMap<>();

    public LarkApprovalDefinitionService(LarkApiClient apiClient,
                                         LarkApprovalProperties properties,
                                         ObjectMapper objectMapper) {
        this.apiClient = apiClient;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public String getDefinition(String approvalType, String approvalCode) {
        try {
            return parseControls(fetchDefinition(approvalType, approvalCode));
        } catch (Exception error) {
            log.warn("查询审批定义失败: {}", error.getMessage());
            return "{\"success\":false,\"message\":\""
                    + escapeJson(error.getMessage()) + "\"}";
        }
    }

    public List<JsonNode> getRawControls(String approvalCode) {
        return getDefinitionEntry(approvalCode).controls;
    }

    /**
     * 获取审批定义中需要发起人指定审批人的节点列表。
     * 返回 List<JsonNode>，每个元素是 node_list 里的原始节点对象，
     * 调用方通过 node_id / name 字段使用。
     */
    public List<JsonNode> getApprovers(String approvalCode) {
        return getDefinitionEntry(approvalCode).approvers;
    }

    private DefinitionEntry getDefinitionEntry(String approvalCode) {
        String key = cacheKey(approvalCode);
        DefinitionEntry cached = definitionCache.get(key);
        if (cached != null && cached.expiresAt > System.currentTimeMillis()) {
            return cached;
        }
        try {
            DefinitionEntry entry = loadDefinitionEntry(approvalCode);
            if (!entry.controls.isEmpty()) {
                definitionCache.put(key, entry);
            }
            return entry;
        } catch (Exception error) {
            log.warn("解析审批定义失败: {}", error.getMessage());
            return new DefinitionEntry(List.of(), List.of(), 0);
        }
    }

    private DefinitionEntry loadDefinitionEntry(String approvalCode) throws Exception {
        String response = fetchDefinition(null, approvalCode);
        log.info("审批定义原始响应: approvalCode={}", approvalCode);
        log.info("审批定义原始响应内容: {}", response);
        JsonNode data = objectMapper.readTree(response).path("data");
        List<JsonNode> controls = new ArrayList<>();
        String formString = data.path("form").asText("");
        if (!formString.isBlank()) {
            JsonNode form = objectMapper.readTree(formString);
            form.forEach(controls::add);
        }
        // 提取需要发起人指定审批人的节点（need_approver=true）
        List<JsonNode> approvers = new ArrayList<>();
        JsonNode nodeList = data.path("node_list");
        if (nodeList.isArray()) {
            for (JsonNode node : nodeList) {
                if (node.path("need_approver").asBoolean(false)) {
                    approvers.add(node);
                }
            }
        }
        log.info("审批定义解析: approvalCode={}, controlCount={}, approverNodeCount={}",
                approvalCode, controls.size(), approvers.size());
        return new DefinitionEntry(controls, approvers,
                System.currentTimeMillis() + CACHE_TTL_MILLIS);
    }

    private String cacheKey(String approvalCode) {
        return approvalCode == null ? "default" : approvalCode.trim();
    }

    /**
     * 解析审批定义 code。优先级：
     * 1. 显式传入的 approvalCode（非 leave/overtime/expense 等别名）
     * 2. approvalType 解析出的 code（leave→template.leave 等）
     * 3. defaultApprovalCode 配置
     * 4. template.leave 作为最终回退
     */
    private String fetchDefinition(String approvalType, String approvalCode) {
        // 1. approvalCode 优先，但要排除 "leave"/"overtime"/"expense" 等被误传的别名
        if (approvalCode != null && !approvalCode.isBlank()
                && !isApprovalTypeAlias(approvalCode)) {
            return callDefinitionApi(approvalCode.trim());
        }
        // 2. approvalType 解析
        if (approvalType != null && !approvalType.isBlank()) {
            String resolved = properties.resolveApprovalCode(approvalType.trim());
            if (resolved != null && !resolved.isBlank()) {
                return callDefinitionApi(resolved.trim());
            }
        }
        // 3. defaultApprovalCode
        String fallback = properties.getDefaultApprovalCode();
        if (fallback != null && !fallback.isBlank()) {
            return callDefinitionApi(fallback.trim());
        }
        // 4. template.leave 兜底
        String leaveCode = properties.resolveApprovalCode("leave");
        if (leaveCode != null && !leaveCode.isBlank()) {
            return callDefinitionApi(leaveCode.trim());
        }
        throw new IllegalArgumentException("缺少审批定义 code");
    }

    private static boolean isApprovalTypeAlias(String value) {
        if (value == null) return false;
        String lower = value.trim().toLowerCase(Locale.ROOT);
        return "leave".equals(lower) || "overtime".equals(lower)
                || "expense".equals(lower);
    }

    private String callDefinitionApi(String code) {
        String path = "/open-apis/approval/v4/approvals/" + code;
        return apiClient.get(path, Map.of(
                "user_id_type", properties.getUserIdType(),
                "user_id", properties.getDefaultUserId(),
                "lang", "zh-CN"));
    }

    private String parseControls(String response) throws Exception {
        JsonNode data = objectMapper.readTree(response).path("data");
        String formString = data.path("form").asText("");
        if (formString.isBlank()) {
            return "{\"success\":false,\"message\":\"审批定义未返回表单信息\"}";
        }
        JsonNode form = objectMapper.readTree(formString);
        List<Map<String, Object>> controls = new ArrayList<>();
        for (JsonNode node : form) {
            Map<String, Object> control = new LinkedHashMap<>();
            control.put("id", node.path("id").asText(""));
            control.put("name", node.path("name").asText(""));
            control.put("type", node.path("type").asText(""));
            control.put("required", node.path("required").asBoolean(false));
            // 透传控件的选项值（如 radioV2 的 options），让 LLM 知道可选值
            JsonNode options = node.path("options");
            if (!options.isArray()) {
                options = node.path("option");
            }
            if (options.isArray() && !options.isEmpty()) {
                List<Map<String, String>> optionList = new ArrayList<>();
                for (JsonNode option : options) {
                    String text = option.path("text").path("zh_cn").asText(
                            option.path("text").asText(""));
                    String value = option.path("value").asText(text);
                    if (!text.isBlank() || !value.isBlank()) {
                        Map<String, String> item = new LinkedHashMap<>();
                        item.put("text", text);
                        item.put("value", value);
                        optionList.add(item);
                    }
                }
                if (!optionList.isEmpty()) {
                    control.put("options", optionList);
                }
            }
            controls.add(control);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("approvalName", data.path("approval_name").asText(""));
        result.put("controls", controls);
        return objectMapper.writeValueAsString(result);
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

    private static String escapeJson(String value) {
        if (value == null) return "";
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }

    /**
     * 缓存条目：控件列表 + 需要发起人指定审批人的节点列表。
     */
    private record DefinitionEntry(List<JsonNode> controls,
                                    List<JsonNode> approvers,
                                    long expiresAt) {
    }
}

package com.youkeda.assistant.feature.lark.approval;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * 飞书审批助手配置。
 */
@Component
@ConfigurationProperties(prefix = "lark.approval")
public class LarkApprovalProperties {

    private boolean enabled = true;
    private String defaultApprovalCode = "";
    private String defaultUserId = "";
    private String userIdType = "open_id";
    private Map<String, String> template = new HashMap<>();
    /**
     * lark-cli 可执行文件路径，用于按姓名搜索飞书用户。
     * 留空时禁用姓名解析能力。
     */
    private String larkCliPath = "";

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getDefaultApprovalCode() {
        return defaultApprovalCode;
    }

    public void setDefaultApprovalCode(String defaultApprovalCode) {
        this.defaultApprovalCode = defaultApprovalCode;
    }

    public String getDefaultUserId() {
        return defaultUserId;
    }

    public void setDefaultUserId(String defaultUserId) {
        this.defaultUserId = defaultUserId;
    }

    public String getUserIdType() {
        return userIdType;
    }

    public void setUserIdType(String userIdType) {
        this.userIdType = userIdType;
    }

    public String getLarkCliPath() {
        return larkCliPath;
    }

    public void setLarkCliPath(String larkCliPath) {
        this.larkCliPath = larkCliPath;
    }

    public Map<String, String> getTemplate() {
        return template;
    }

    public void setTemplate(Map<String, String> template) {
        this.template = template;
    }

    public String resolveApprovalCode(String approvalType) {
        if (approvalType == null || approvalType.isBlank()) {
            return defaultApprovalCode;
        }
        String key = approvalType.trim().toLowerCase();
        return template.getOrDefault(key, defaultApprovalCode);
    }
}

package com.youkeda.assistant.platform.tool.runtime;

import java.util.Set;

/**
 * 全局工具注册和执行端口。
 */
public interface AgentToolRegistry {

    Set<String> names();

    AgentToolResult execute(AgentToolCall call, ExecutionContext context);

    record ExecutionContext(
            String correlationKey,
            String turnId,
            Set<String> allowedToolNames,
            String agentId,
            String skillId,
            Set<String> approvedToolNames,
            String knowledgeAccountId,
            String wechatFromUserId) {

        public ExecutionContext {
            allowedToolNames = allowedToolNames == null ? Set.of() : Set.copyOf(allowedToolNames);
            agentId = agentId == null || agentId.isBlank()
                    ? AgentToolAllowlistCatalog.UNKNOWN_AGENT : agentId;
            skillId = skillId == null ? "" : skillId;
            approvedToolNames = approvedToolNames == null
                    ? Set.of() : Set.copyOf(approvedToolNames);
            knowledgeAccountId = knowledgeAccountId == null ? "" : knowledgeAccountId;
            wechatFromUserId = wechatFromUserId == null ? "" : wechatFromUserId;
        }

        public ExecutionContext(String correlationKey, String turnId) {
            this(correlationKey, turnId, Set.of(),
                    AgentToolAllowlistCatalog.UNKNOWN_AGENT, "", Set.of(), "", "");
        }

        public ExecutionContext(
                String correlationKey,
                String turnId,
                Set<String> allowedToolNames) {
            this(correlationKey, turnId, allowedToolNames,
                    AgentToolAllowlistCatalog.CHAT_AGENT, "legacy-skill", Set.of(), "", "");
        }

        public ExecutionContext(
                String correlationKey,
                String turnId,
                Set<String> allowedToolNames,
                String agentId,
                String skillId,
                Set<String> approvedToolNames) {
            this(correlationKey, turnId, allowedToolNames, agentId, skillId,
                    approvedToolNames, "", "");
        }
    }
}

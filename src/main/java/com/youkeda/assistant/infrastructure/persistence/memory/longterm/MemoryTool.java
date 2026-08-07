package com.youkeda.assistant.infrastructure.persistence.memory.longterm;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import com.youkeda.assistant.platform.memory.conversation.model.LongTermMemory;
import com.youkeda.assistant.platform.tool.context.ToolExecutionContext;
import com.youkeda.assistant.platform.tool.context.ToolExecutionContextHolder;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@ToolBean
public final class MemoryTool {
    private final MemoryService service;
    private final ObjectMapper objectMapper;

    public MemoryTool(MemoryService service, ObjectMapper objectMapper) {
        this.service = service;
        this.objectMapper = objectMapper;
    }

    @Tool("保存或更新当前用户明确、稳定且未来有用的长期记忆。不得保存密码、验证码、密钥、令牌或临时闲聊。")
    public String saveMemory(
            @P("分类：PROFILE、PREFERENCE、GOAL、PROJECT、HABIT、OTHER") String category,
            @P("稳定的英文键，例如 name、city、favorite_poet、preferred_language") String key,
            @P("需要记住的内容") String value) {
        try {
            ToolExecutionContext context = ToolExecutionContextHolder.require();
            LongTermMemory memory = service.save(context.userId(), context.turnId(),
                    MemoryCategory.parse(category), key, value);
            return result(true).set("memory", json(memory)).toString();
        } catch (IllegalArgumentException | IllegalStateException e) {
            return error(e.getMessage());
        }
    }

    @Tool("搜索当前用户的长期记忆。当前对话没有用户资料、偏好、习惯、目标或项目背景答案时调用。")
    public String searchMemory(
            @P("自然语言查询，例如：我喜欢谁的诗") String query,
            @P(value = "可选分类", required = false) String category,
            @P(value = "最多返回数量，默认5，最大10", required = false) Integer limit) {
        try {
            ToolExecutionContext context = ToolExecutionContextHolder.require();
            MemoryCategory parsed = category == null || category.isBlank()
                    ? null : MemoryCategory.parse(category);
            return listResult(service.search(context.userId(), query, parsed, limit == null ? 5 : limit));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return error(e.getMessage());
        }
    }

    @Tool("列出当前用户已经保存的有效长期记忆。")
    public String listMemories(
            @P(value = "可选分类", required = false) String category,
            @P(value = "最多返回数量，默认20，最大50", required = false) Integer limit) {
        try {
            ToolExecutionContext context = ToolExecutionContextHolder.require();
            MemoryCategory parsed = category == null || category.isBlank()
                    ? null : MemoryCategory.parse(category);
            return listResult(service.list(context.userId(), parsed, limit == null ? 20 : limit));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return error(e.getMessage());
        }
    }

    @Tool("删除或忘记当前用户的一条长期记忆。只能删除当前用户自己的记忆。")
    public String deleteMemory(@P("记忆ID，由搜索或列表工具返回") long memoryId) {
        try {
            ToolExecutionContext context = ToolExecutionContextHolder.require();
            boolean deleted = service.delete(context.userId(), memoryId);
            ObjectNode node = result(deleted);
            node.put("memoryId", memoryId);
            node.put("message", deleted ? "记忆已删除" : "记忆不存在、无权操作或已经删除");
            return node.toString();
        } catch (IllegalStateException e) {
            return error(e.getMessage());
        }
    }

    private String listResult(List<LongTermMemory> memories) {
        ArrayNode items = objectMapper.createArrayNode();
        memories.forEach(m -> items.add(json(m)));
        ObjectNode node = result(true);
        node.put("count", items.size());
        node.set("memories", items);
        return node.toString();
    }

    private ObjectNode json(LongTermMemory memory) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("memoryId", memory.getId());
        node.put("category", memory.getCategory());
        node.put("key", memory.getMemoryKey());
        node.put("value", memory.getMemoryValue());
        if (memory.getUpdatedAt() != null) node.put("updatedAt", memory.getUpdatedAt().toString());
        return node;
    }

    private ObjectNode result(boolean success) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("success", success);
        return node;
    }

    private String error(String message) {
        ObjectNode node = result(false);
        node.put("error", message);
        return node.toString();
    }
}

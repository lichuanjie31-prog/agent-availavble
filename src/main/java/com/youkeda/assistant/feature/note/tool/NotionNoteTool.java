package com.youkeda.assistant.feature.note.tool;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.youkeda.assistant.feature.note.application.ConversationNoteService;
import com.youkeda.assistant.feature.note.application.NoteSaveResult;
import com.youkeda.assistant.feature.note.port.NoteAccountPort;
import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import com.youkeda.assistant.platform.tool.context.ToolExecutionContext;
import com.youkeda.assistant.platform.tool.context.ToolExecutionContextHolder;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.springframework.stereotype.Component;

@Component
@ToolBean
public final class NotionNoteTool {
    private final ConversationNoteService service;
    private final ObjectMapper objectMapper;

    public NotionNoteTool(ConversationNoteService service, ObjectMapper objectMapper) {
        this.service = service;
        this.objectMapper = objectMapper;
    }

    @Tool("仅当用户明确要求连接或绑定 Notion 时调用。为当前微信用户创建专属 OAuth 授权链接。")
    public String connectNotion() {
        return execute(context -> {
            String url = service.connect(context.userId());
            ObjectNode result = success("请在 10 分钟内打开链接并完成 Notion 授权");
            result.put("authorizationUrl", url);
            return result;
        });
    }

    @Tool("仅当用户询问 Notion 连接状态时调用。")
    public String getNotionConnectionStatus() {
        return execute(context -> {
            NoteAccountPort.ConnectionStatus status = service.status(context.userId());
            ObjectNode result = success(status.connected() ? "Notion 已连接" : "Notion 未连接");
            result.put("connected", status.connected());
            result.put("workspaceName", status.workspaceName());
            result.put("databaseUrl", status.databaseUrl());
            return result;
        });
    }

    @Tool("仅当用户明确要求断开 Notion 时调用。断开当前微信用户自己的 Notion 连接。")
    public String disconnectNotion() {
        return execute(context -> {
            service.disconnect(context.userId());
            return success("Notion 已断开");
        });
    }

    @Tool("仅当用户明确说保存笔记、保存到 Notion 或同义表达时调用。总结并保存上次成功保存后到现在的全部对话；首次保存取最近 24 小时。")
    public String saveConversationNote(
            @P(value = "可选的 Notion 数据库 URL；用户未指定时必须留空", required = false)
            String databaseUrl) {
        return execute(context -> {
            NoteSaveResult saved = service.save(context.userId(), context.turnId(), databaseUrl);
            ObjectNode result = success(saved.message());
            result.put("saved", saved.saved());
            result.put("messageCount", saved.messageCount());
            if (saved.pageUrl() != null) result.put("pageUrl", saved.pageUrl());
            return result;
        });
    }

    private String execute(Action action) {
        try {
            return action.run(ToolExecutionContextHolder.require()).toString();
        } catch (IllegalArgumentException | IllegalStateException error) {
            ObjectNode result = objectMapper.createObjectNode();
            result.put("success", false);
            result.put("error", error.getMessage());
            return result.toString();
        }
    }

    private ObjectNode success(String message) {
        ObjectNode result = objectMapper.createObjectNode();
        result.put("success", true);
        result.put("message", message);
        return result;
    }

    @FunctionalInterface
    private interface Action {
        ObjectNode run(ToolExecutionContext context);
    }
}

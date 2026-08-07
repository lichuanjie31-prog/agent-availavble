package com.youkeda.assistant.feature.chat.tool.reminder;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import com.youkeda.assistant.platform.tool.context.ToolExecutionContext;
import com.youkeda.assistant.platform.tool.context.ToolExecutionContextHolder;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.ZoneId;

@Component
@ToolBean
public final class ReminderTool {
    private static final Logger log = LoggerFactory.getLogger(ReminderTool.class);
    private final ReminderService service;
    private final ObjectMapper objectMapper;

    public ReminderTool(ReminderService service, ObjectMapper objectMapper) {
        this.service = service;
        this.objectMapper = objectMapper;
    }

    @Tool("创建一次性提醒。triggerAt 必须是 DateTimeTool 解析出的绝对时间；不要把用户ID作为参数传入。")
    public String createReminder(
            @P("提醒时间，格式 yyyy-MM-dd HH:mm:ss") String triggerAt,
            @P("提醒内容") String content,
            @P(value = "时区，默认 Asia/Shanghai", required = false) String zoneId) {
        try {
            ToolExecutionContext context = ToolExecutionContextHolder.require();
            String deliveryKey = context.wechatFromUserId().isBlank() ? ""
                    : context.knowledgeAccountId() + ":" + context.wechatFromUserId();
            log.info("🔍 createReminder context: userId={}, knowledgeAccountId={}, wechatFromUserId={}, deliveryKey={}",
                    context.userId(), context.knowledgeAccountId(), context.wechatFromUserId(), deliveryKey);
            Reminder reminder = service.create(context.userId(), deliveryKey,
                    context.turnId(), context.toolCallId(), content, triggerAt, zoneId);
            return reminderJson(reminder).put("success", true).toString();
        } catch (IllegalArgumentException | IllegalStateException e) {
            return error(e.getMessage());
        }
    }

    @Tool("列出当前用户尚未发送的提醒。")
    public String listReminders() {
        try {
            ToolExecutionContext context = ToolExecutionContextHolder.require();
            ArrayNode items = objectMapper.createArrayNode();
            service.listActive(context.userId()).forEach(r -> items.add(reminderJson(r)));
            ObjectNode result = objectMapper.createObjectNode();
            result.put("success", true);
            result.put("count", items.size());
            result.set("reminders", items);
            return result.toString();
        } catch (IllegalStateException e) {
            return error(e.getMessage());
        }
    }

    @Tool("取消当前用户的一条尚未发送的提醒。")
    public String cancelReminder(@P("提醒ID，由 listReminders 返回") long reminderId) {
        try {
            ToolExecutionContext context = ToolExecutionContextHolder.require();
            boolean cancelled = service.cancel(context.userId(), reminderId);
            ObjectNode result = objectMapper.createObjectNode();
            result.put("success", cancelled);
            result.put("reminderId", reminderId);
            result.put("message", cancelled ? "提醒已取消" : "提醒不存在、无权操作或已无法取消");
            return result.toString();
        } catch (IllegalStateException e) {
            return error(e.getMessage());
        }
    }

    private ObjectNode reminderJson(Reminder reminder) {
        ObjectNode result = objectMapper.createObjectNode();
        result.put("reminderId", reminder.getId());
        result.put("content", reminder.getContent());
        result.put("triggerAt", reminder.getTriggerTime().atZone(ZoneId.of(reminder.getZoneId()))
                .format(ReminderService.INPUT_FORMAT));
        result.put("zoneId", reminder.getZoneId());
        result.put("status", reminder.getStatus().name());
        return result;
    }

    private String error(String message) {
        ObjectNode result = objectMapper.createObjectNode();
        result.put("success", false);
        result.put("error", message);
        return result.toString();
    }
}

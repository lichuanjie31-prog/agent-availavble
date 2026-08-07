package com.youkeda.assistant.feature.chat.tool.steam;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 启动时清理 Steam 工具调试过程中产生的脏数据。
 * <p>
 * 上一轮调试中 AgentMemoryManager 序列化 ToolExecutionRequest 失败时，部分 tool_call
 * 记录写入了数据库但 content 字段为空。重新加载时 AiMessage.from(null, requests) 会抛
 * "text cannot be null or blank"，导致整个机器人无法处理消息。
 * 此类在应用启动时自动删除这些无效记录，避免阻塞消息处理。
 */
@Component
public class SteamStartupCleanup {

    private static final Logger log = LoggerFactory.getLogger(SteamStartupCleanup.class);

    private final JdbcTemplate jdbcTemplate;

    public SteamStartupCleanup(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostConstruct
    public void cleanup() {
        int deleted = jdbcTemplate.update(
                "DELETE FROM chat_message WHERE message_type = 'tool_call' AND (content IS NULL OR content = '')");
        if (deleted > 0) {
            log.info("已清理 {} 条 Steam 工具调试产生的脏数据（tool_call content 为空）", deleted);
        }
    }
}

package com.youkeda.assistant.infrastructure.mcp.notion;

import com.youkeda.assistant.feature.note.domain.ConversationNote;
import com.youkeda.assistant.feature.note.port.NotePublisher;
import com.youkeda.assistant.infrastructure.mcp.notion.client.NotionMcpClient;
import com.youkeda.assistant.infrastructure.mcp.notion.client.NotionMcpResultParser;
import com.youkeda.assistant.infrastructure.mcp.notion.oauth.NotionOAuthService;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public final class NotionNotePublisher implements NotePublisher {
    private static final String CREATE_DATABASE = "notion-create-database";
    private static final String CREATE_PAGES = "notion-create-pages";
    private static final String FETCH = "notion-fetch";
    private static final DateTimeFormatter NOTION_DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSXXX");
    private final NotionOAuthService oauth;
    private final NotionMcpClient mcp;

    public NotionNotePublisher(NotionOAuthService oauth, NotionMcpClient mcp) {
        this.oauth = oauth;
        this.mcp = mcp;
    }

    @Override
    public PublishResult publish(String userId, ConversationNote note, String requestedDatabaseUrl) {
        NotionOAuthService.ConnectionAccess access = oauth.access(userId);
        try (NotionMcpClient.Session session = mcp.connect(access.accessToken())) {
            Set<String> tools = session.tools();
            requireTool(tools, CREATE_PAGES);
            Destination destination = destination(session, tools, userId, access,
                    requestedDatabaseUrl);
            Map<String, Object> properties = new LinkedHashMap<>();
            properties.put("标题", note.title());
            properties.put("分类", note.category());
            properties.put("标签", formatTags(note.tags()));
            putDateTime(properties, "对话开始时间", note.conversationStartedAt());
            putDateTime(properties, "对话结束时间", note.conversationEndedAt());
            putDateTime(properties, "保存时间", note.savedAt());
            Map<String, Object> page = new LinkedHashMap<>();
            page.put("properties", properties);
            page.put("content", note.markdown());
            String response = session.call(CREATE_PAGES, Map.of(
                    "parent", Map.of("data_source_id", destination.dataSourceId()),
                    "pages", List.of(page)));
            return new PublishResult(NotionMcpResultParser.firstUrl(response),
                    destination.databaseUrl());
        }
    }

    private Destination destination(NotionMcpClient.Session session, Set<String> tools,
                                    String userId,
                                    NotionOAuthService.ConnectionAccess access,
                                    String requestedUrl) {
        if (requestedUrl != null && !requestedUrl.isBlank()) {
            requireTool(tools, FETCH);
            String fetched = session.call(FETCH, Map.of("id", requestedUrl.trim()));
            return new Destination(NotionMcpResultParser.requireDataSourceId(fetched),
                    requestedUrl.trim());
        }
        if (access.dataSourceId() != null && !access.dataSourceId().isBlank()) {
            return new Destination(access.dataSourceId(), access.databaseUrl());
        }
        requireTool(tools, CREATE_DATABASE);
        String schema = """
                CREATE TABLE "微信对话笔记" (
                  "标题" TITLE,
                  "分类" RICH_TEXT,
                  "标签" RICH_TEXT,
                  "对话开始时间" DATE,
                  "对话结束时间" DATE,
                  "保存时间" DATE
                )
                """;
        String response = session.call(CREATE_DATABASE, Map.of(
                "schema", schema,
                "description", "由微信机器人自动整理的对话总结"));
        String dataSourceId = NotionMcpResultParser.requireDataSourceId(response);
        String databaseUrl = NotionMcpResultParser.firstUrl(response);
        oauth.bindDatabase(userId, dataSourceId, databaseUrl);
        return new Destination(dataSourceId, databaseUrl);
    }

    private static void requireTool(Set<String> tools, String required) {
        if (!tools.contains(required)) {
            throw new IllegalStateException("Notion MCP 当前未提供工具：" + required);
        }
    }

    static String formatDateTime(LocalDateTime value) {
        return value.atZone(ZoneId.systemDefault()).format(NOTION_DATE_TIME);
    }

    static void putDateTime(Map<String, Object> properties, String propertyName,
                            LocalDateTime value) {
        String prefix = "date:" + propertyName + ":";
        properties.put(prefix + "start", formatDateTime(value));
        properties.put(prefix + "end", null);
        properties.put(prefix + "is_datetime", 1);
    }

    static String formatTags(List<String> tags) {
        return String.join("、", tags);
    }

    private record Destination(String dataSourceId, String databaseUrl) { }
}

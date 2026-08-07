package com.youkeda.assistant.infrastructure.mcp.notion.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NotionMcpResultParserTest {
    @Test
    void extractsDataSourceAndNotionUrl() {
        String response = """
                <data-source url="collection://12345678-1234-1234-1234-123456789abc">
                created https://www.notion.so/Wechat-12345678123412341234123456789abc)
                """;
        assertEquals("12345678-1234-1234-1234-123456789abc",
                NotionMcpResultParser.requireDataSourceId(response));
        assertEquals("https://www.notion.so/Wechat-12345678123412341234123456789abc",
                NotionMcpResultParser.firstUrl(response));
    }

    @Test
    void rejectsMissingDataSource() {
        assertThrows(IllegalStateException.class,
                () -> NotionMcpResultParser.requireDataSourceId("created"));
    }
}

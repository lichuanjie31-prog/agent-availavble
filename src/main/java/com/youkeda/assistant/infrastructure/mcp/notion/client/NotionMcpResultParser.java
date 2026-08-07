package com.youkeda.assistant.infrastructure.mcp.notion.client;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class NotionMcpResultParser {
    private static final Pattern DATA_SOURCE = Pattern.compile(
            "(?:collection://|data_source_id[\\\"'=:\\s]+)([0-9a-fA-F-]{32,36})");
    private static final Pattern URL = Pattern.compile(
            "https://(?:www\\.)?notion\\.(?:so|site)/[^\\s\\\"<>]+", Pattern.CASE_INSENSITIVE);

    private NotionMcpResultParser() {
    }

    public static String requireDataSourceId(String response) {
        Matcher matcher = DATA_SOURCE.matcher(response == null ? "" : response);
        if (!matcher.find()) {
            throw new IllegalStateException("Notion 返回结果中缺少 data source id");
        }
        return matcher.group(1);
    }

    public static String firstUrl(String response) {
        Matcher matcher = URL.matcher(response == null ? "" : response);
        return matcher.find() ? trimPunctuation(matcher.group()) : "";
    }

    private static String trimPunctuation(String value) {
        return value.replaceFirst("[),.;，。；]+$", "");
    }
}

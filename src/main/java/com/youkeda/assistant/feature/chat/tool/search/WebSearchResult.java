package com.youkeda.assistant.feature.chat.tool.search;

/**
 * 网页搜索结果条目
 */
public record WebSearchResult(
        /** 搜索结果标题 */
        String title,
        /** 摘要/描述 */
        String snippet,
        /** 链接 */
        String url,
        /** 来源网站域名 */
        String source,
        /** 排名位置 */
        int position
) {}

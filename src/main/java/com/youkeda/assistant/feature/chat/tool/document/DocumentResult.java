package com.youkeda.assistant.feature.chat.tool.document;

/**
 * 文档创建结果
 */
public record DocumentResult(
        boolean success,
        String message,
        String filePath,
        long fileSize
) {

    public static DocumentResult ok(String message, String filePath, long fileSize) {
        return new DocumentResult(true, message, filePath, fileSize);
    }

    public static DocumentResult fail(String message) {
        return new DocumentResult(false, message, null, 0);
    }
}

package com.youkeda.assistant.platform.logging;

/** 日志文本格式化公共工具：压缩超长文本、缩短长 id，保证日志单行可读。 */
public final class LogSupport {

    private LogSupport() {
    }

    /** 压缩换行/连续空白并截断到 120 字符，避免日志被长内容刷屏。 */
    public static String preview(String value) {
        if (value == null) return "";
        String oneLine = value.replaceAll("\\s+", " ").trim();
        return oneLine.length() > 120 ? oneLine.substring(0, 120) + "…" : oneLine;
    }

    /** 截断 userId/accountId 等长 id，保留前 8 位便于在日志中区分。 */
    public static String shortId(String value) {
        if (value == null || value.length() <= 8) return String.valueOf(value);
        return value.substring(0, 8) + "…";
    }
}

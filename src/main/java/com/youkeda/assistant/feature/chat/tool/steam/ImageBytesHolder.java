package com.youkeda.assistant.feature.chat.tool.steam;

/**
 * 待发送图片字节的静态持有者。
 * <p>
 * SteamTool 的热点图方法生成 PNG 图片后，将字节存入此处；
 * AgentMessageProcessor 在 postprocess 阶段取出并发送到聊天框。
 * 由 UserConcurrencyGuard 保证每次取走即清空，无跨请求竞态。
 */
public class ImageBytesHolder {

    private static volatile byte[] pendingBytes;

    /**
     * 存入待发送的图片字节，仅保留最后一次设置的值。
     */
    public static void set(byte[] bytes) {
        pendingBytes = bytes;
    }

    /**
     * 取走并清除待发送的图片字节。返回 null 表示无待发送图片。
     */
    public static byte[] getAndClear() {
        byte[] b = pendingBytes;
        pendingBytes = null;
        return b;
    }
}

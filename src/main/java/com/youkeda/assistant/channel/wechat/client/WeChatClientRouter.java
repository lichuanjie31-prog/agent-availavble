package com.youkeda.assistant.channel.wechat.client;

import com.github.wechat.ilink.sdk.ILinkClient;
import com.github.wechat.ilink.sdk.core.model.CDNMedia;
import com.youkeda.assistant.channel.wechat.message.model.WeChatConversationKey;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 微信消息发送路由器（多账号消息发送的统一入口）
 *
 * <p>所有需要向微信用户发送消息的组件（AgentMessageProcessor、ReminderSender 等）
 * 都通过此类发送，而不是直接操作 ILinkClient。
 *
 * <p>路由逻辑：根据 accountId 从 {@link WeChatClientRegistry} 获取对应的 ILinkClient 实例。
 *
 * <p>使用示例：
 * <pre>
 *   // 发送文本消息
 *   router.sendText(accountId, userId, "你好");
 *
 *   // 发送图片
 *   router.sendImage(accountId, userId, imageBytes, "photo.jpg", "");
 *
 *   // 通过 conversationKey 发送（兼容旧格式）
 *   router.sendTextToConversation("accountId:userId", "你好");
 * </pre>
 *
 * @see WeChatClientRegistry 提供 accountId → ILinkClient 的路由
 * @see WeChatConversationKey conversationKey 的解析
 */
@Component
public class WeChatClientRouter {

    /** 在线客户端注册表 */
    private final WeChatClientRegistry registry;

    public WeChatClientRouter(WeChatClientRegistry registry) {
        this.registry = registry;
    }

    /**
     * 发送"正在输入"状态
     *
     * @param accountId 发送方的微信账号ID
     * @param userId    接收方的微信用户ID
     */
    public void startTyping(String accountId, String userId) throws IOException {
        registry.require(accountId).startTyping(userId);
    }

    /** 停止指定会话的“正在输入”状态。 */
    public void stopTyping(String accountId, String userId) throws IOException {
        registry.require(accountId).stopTyping(userId);
    }

    /**
     * 发送文本消息
     *
     * @param accountId 发送方的微信账号ID
     * @param userId    接收方的微信用户ID
     * @param text      消息内容
     */
    public void sendText(String accountId, String userId, String text) throws IOException {
        registry.require(accountId).sendText(userId, text);
    }

    /**
     * 发送图片消息
     *
     * @param accountId   发送方的微信账号ID
     * @param userId      接收方的微信用户ID
     * @param bytes       图片字节数组
     * @param fileName    文件名
     * @param description 图片描述
     */
    public void sendImage(String accountId, String userId, byte[] bytes,
                          String fileName, String description) throws IOException {
        registry.require(accountId).sendImage(userId, bytes, fileName, description);
    }

    /**
     * 发送文件消息
     *
     * @param accountId   发送方的微信账号ID
     * @param userId      接收方的微信用户ID
     * @param bytes       文件字节数组
     * @param fileName    文件名
     * @param description 文件描述
     */
    public void sendFile(String accountId, String userId, byte[] bytes,
                         String fileName, String description) throws IOException {
        registry.require(accountId).sendFile(userId, bytes, fileName, description);
    }

    /**
     * 下载微信 CDN 媒体文件（图片、语音、文件等）
     *
     * @param accountId 账号ID
     * @param media     CDN 媒体对象
     * @return 文件字节数组
     */
    public byte[] downloadMedia(String accountId, CDNMedia media) throws IOException {
        return registry.require(accountId).downloadMedia(media);
    }

    /**
     * 通过 conversationKey 发送文本消息（兼容旧格式）
     *
     * <p>conversationKey 格式：
     * <ul>
     *   <li>新格式："{accountId}:{userId}" → 直接解析出 accountId 和 userId</li>
     *   <li>旧格式：直接是 userId → 仅在只有一个账号在线时可安全路由</li>
     * </ul>
     *
     * @param conversationKey 会话标识
     * @param text            消息内容
     * @throws IllegalStateException 旧格式且多个账号在线时无法路由
     */
    public void sendTextToConversation(String conversationKey, String text) throws IOException {
        try {
            // 尝试新格式解析：accountId:userId
            WeChatConversationKey key = WeChatConversationKey.parse(conversationKey);
            sendText(key.accountId(), key.userId(), text);
        } catch (IllegalArgumentException legacyKey) {
            // 旧格式（纯 userId），仅在恰好一个账号在线时才能安全路由
            var only = registry.onlyClient().orElseThrow(() ->
                    new IllegalStateException("旧提醒缺少 accountId，且当前不止一个微信账号在线"));
            only.getValue().sendText(conversationKey, text);
        }
    }
}

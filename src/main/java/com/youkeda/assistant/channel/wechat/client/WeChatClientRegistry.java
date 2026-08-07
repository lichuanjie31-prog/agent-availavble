package com.youkeda.assistant.channel.wechat.client;

import com.github.wechat.ilink.sdk.ILinkClient;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 在线微信客户端注册表（轻量级路由表）
 *
 * <p>维护当前在线的所有 ILinkClient 实例，以 accountId 为 key。
 * 被 {@link WeChatClientRouter} 用来根据 accountId 快速找到对应的客户端实例。
 *
 * <p>与 {@link WeChatClientManager#sessions} 的区别：
 * <ul>
 *   <li>sessions 包含完整的运行时状态（状态、二维码、轮询线程等）</li>
 *   <li>registry 只存 ILinkClient 引用，用于消息发送时的快速路由</li>
 * </ul>
 *
 * <p>线程安全：底层使用 ConcurrentHashMap。
 *
 * @see WeChatClientRouter 使用 Registry 进行消息路由
 * @see WeChatClientManager 负责 register/unregister 的调用
 */
@Component
public class WeChatClientRegistry {

    /** 在线客户端映射表：accountId → ILinkClient */
    private final Map<String, ILinkClient> clients = new ConcurrentHashMap<>();

    /**
     * 注册客户端（账号上线时调用）
     *
     * @param accountId 账号ID
     * @param client    ILinkClient 实例
     */
    public void register(String accountId, ILinkClient client) {
        clients.put(accountId, client);
    }

    /**
     * 查找客户端（可能不存在）
     *
     * @param accountId 账号ID
     * @return 客户端实例（Optional 包装）
     */
    public Optional<ILinkClient> find(String accountId) {
        return Optional.ofNullable(clients.get(accountId));
    }

    /**
     * 获取客户端（必须存在，否则抛异常）
     *
     * <p>用于消息发送等必须在线的场景。
     *
     * @param accountId 账号ID
     * @return 客户端实例
     * @throws IllegalStateException 账号不在线
     */
    public ILinkClient require(String accountId) {
        ILinkClient client = clients.get(accountId);
        if (client == null) throw new IllegalStateException("微信账号不在线: " + accountId);
        return client;
    }

    /**
     * 注销客户端（账号下线时调用）
     *
     * <p>使用 expected 参数做引用比较，防止误删其他线程新注册的同 accountId 客户端。
     *
     * @param accountId 账号ID
     * @param expected  期望的客户端实例（引用比较）
     */
    public void unregister(String accountId, ILinkClient expected) {
        clients.remove(accountId, expected);
    }

    /**
     * 获取唯一的在线客户端（用于兼容旧格式的 conversationKey）
     *
     * <p>当只有一个账号在线时，旧格式的提醒（不包含 accountId）可以安全路由。
     * 多账号在线时返回 empty，调用方应抛异常。
     */
    public Optional<Map.Entry<String, ILinkClient>> onlyClient() {
        if (clients.size() != 1) return Optional.empty();
        return clients.entrySet().stream().findFirst();
    }
}

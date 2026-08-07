package com.youkeda.assistant.channel.wechat.client;

import com.github.wechat.ilink.sdk.ILinkClient;
import com.youkeda.assistant.channel.wechat.message.model.WeChatAccountStatus;

import java.time.Instant;

/**
 * 微信账号运行时会话（单个账号的状态容器）
 *
 * <p>每个登录的微信账号在内存中对应一个 WeChatClientSession 实例，
 * 包含该账号的 ILinkClient 客户端、当前状态、二维码信息、轮询线程等。
 *
 * <p>生命周期：
 * <pre>
 *   创建 → WAITING_FOR_SCAN（等待扫码）
 *       → ONLINE（扫码成功，正常在线）
 *       → OFFLINE（网络断开，SDK 自动重连中）
 *       → STOPPED（用户主动停止）
 *       → FAILED / RELOGIN_REQUIRED（异常，需重新登录）
 * </pre>
 *
 * <p>线程安全：所有可变字段使用 {@code volatile} 修饰，
 * 因为会被轮询线程、定时任务线程、主线程等多个线程并发访问。
 *
 * @see WeChatClientManager 管理所有 Session 的生命周期
 */
public class WeChatClientSession {

    /** 账号唯一标识（UUID），在整个系统中不变 */
    private final String accountId;

    /** 微信 SDK 客户端实例，负责与微信服务器通信 */
    private final ILinkClient client;

    /** 当前账号状态（volatile 保证多线程可见性） */
    private volatile WeChatAccountStatus status;

    /** 待扫描的二维码内容（URL 或文本），扫码成功后清为 null */
    private volatile String qrCodeContent;

    /** 二维码过期时间，过期后需重新申请登录 */
    private volatile Instant qrCodeExpiresAt;

    /** 消息轮询虚拟线程，用于中断轮询 */
    private volatile Thread poller;

    /** 最近一次错误信息（用于前端展示） */
    private volatile String lastError;

    public WeChatClientSession(String accountId, ILinkClient client,
                               WeChatAccountStatus status) {
        this.accountId = accountId;
        this.client = client;
        this.status = status;
    }

    public String getAccountId() { return accountId; }
    public ILinkClient getClient() { return client; }
    public WeChatAccountStatus getStatus() { return status; }
    public void setStatus(WeChatAccountStatus status) { this.status = status; }
    public String getQrCodeContent() { return qrCodeContent; }
    public void setQrCodeContent(String qrCodeContent) { this.qrCodeContent = qrCodeContent; }
    public Instant getQrCodeExpiresAt() { return qrCodeExpiresAt; }
    public void setQrCodeExpiresAt(Instant qrCodeExpiresAt) { this.qrCodeExpiresAt = qrCodeExpiresAt; }
    public Thread getPoller() { return poller; }
    public void setPoller(Thread poller) { this.poller = poller; }
    public String getLastError() { return lastError; }
    public void setLastError(String lastError) { this.lastError = lastError; }
}

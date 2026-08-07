package com.youkeda.assistant.channel.wechat.client;

import com.github.wechat.ilink.sdk.ILinkClient;
import com.github.wechat.ilink.sdk.ILinkClientBuilder;
import com.github.wechat.ilink.sdk.core.config.ILinkConfig;
import com.github.wechat.ilink.sdk.core.context.ResumeContext;
import com.github.wechat.ilink.sdk.core.listener.OnDisconnectListener;
import com.github.wechat.ilink.sdk.core.listener.OnLoginListener;
import com.github.wechat.ilink.sdk.core.listener.OnMessageListener;
import com.youkeda.assistant.bootstrap.config.WeChatClientProperties;
import org.springframework.stereotype.Component;

/**
 * 微信 ILinkClient 实例工厂
 *
 * <p>每次调用 {@link #create} 都会创建一个全新的 ILinkClient 实例。
 * 每个微信账号对应一个独立的 ILinkClient，互不干扰。
 *
 * <p>创建时注入四个核心监听器：
 * <ul>
 *   <li>{@link OnMessageListener} → 消息到达时触发（由 WeChatMessageListenerFactory 创建）</li>
 *   <li>{@link OnLoginListener} → 登录成功/失败时触发</li>
 *   <li>{@link OnDisconnectListener} → 断线/重连时触发</li>
 * </ul>
 *
 * <p>支持两种创建模式：
 * <ul>
 *   <li>首次登录：resumeContext = null，需要扫码</li>
 *   <li>恢复登录：resumeContext 从 MySQL 加载，直接恢复登录状态</li>
 * </ul>
 *
 * @see WeChatClientManager 调用此工厂创建客户端
 * @see WeChatClientProperties 配置参数来源
 */
@Component
public class WeChatClientFactory {

    /** 配置属性（线程池、超时、队列等） */
    private final WeChatClientProperties properties;

    public WeChatClientFactory(WeChatClientProperties properties) {
        this.properties = properties;
    }

    /**
     * 创建 ILinkClient 实例
     *
     * @param resumeContext    恢复上下文（首次登录传 null，恢复登录传从 MySQL 解密的上下文）
     * @param messageListener  消息监听器（每个账号独立，绑定 accountId）
     * @param loginListener    登录结果监听器
     * @param disconnectListener 断线重连监听器
     * @return 全新的 ILinkClient 实例
     */
    public ILinkClient create(ResumeContext resumeContext,
                              OnMessageListener messageListener,
                              OnLoginListener loginListener,
                              OnDisconnectListener disconnectListener) {
        // 构建 SDK 配置（线程池、超时等）
        ILinkConfig config = ILinkConfig.builder()
                .loginTimeoutMs(properties.getLoginTimeout().toMillis())
                .ioCoreThreads(properties.getIoCoreThreads())
                .ioMaxThreads(properties.getIoMaxThreads())
                .schedulerThreads(properties.getSchedulerThreads())
                .queueCapacity(properties.getQueueCapacity())
                .build();

        // 构建客户端，注入监听器
        ILinkClientBuilder builder = ILinkClient.builder()
                .config(config)
                .onMessage(messageListener)
                .onLogin(loginListener)
                .onDisconnect(disconnectListener);

        // 如果有恢复上下文，注入以跳过扫码
        if (resumeContext != null) builder.resumeContext(resumeContext);

        return builder.build();
    }
}

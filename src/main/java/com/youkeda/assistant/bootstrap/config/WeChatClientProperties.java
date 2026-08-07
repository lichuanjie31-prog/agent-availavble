package com.youkeda.assistant.bootstrap.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 微信多账号客户端配置属性
 *
 * <p>对应 application.properties 中的 agent.wechat.* 配置项。
 * 由 {@link WeChatExecutorConfig} 通过 @EnableConfigurationProperties 启用。
 *
 * <p>配置示例：
 * <pre>
 *   agent.wechat.max-accounts=20
 *   agent.wechat.max-concurrent-messages=20
 *   agent.wechat.login-timeout=3m
 *   agent.wechat.resume-save-delay=1s
 *   agent.wechat.auto-restore=true
 *   agent.wechat.session-secret=${WECHAT_SESSION_SECRET:}
 * </pre>
 *
 * @see WeChatClientManager 使用这些配置
 * @see WeChatClientFactory 使用线程池相关配置
 * @see WeChatMessageDispatcher 使用 maxConcurrentMessages
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "agent.wechat")
public class WeChatClientProperties {

    /** 最大微信账号数量（默认20） */
    private int maxAccounts = 20;

    /** 最大并发消息处理数（默认20） */
    private int maxConcurrentMessages = 20;

    /** 扫码登录超时时间（默认3分钟） */
    private Duration loginTimeout = Duration.ofMinutes(3);

    /**
     * 会话恢复上下文保存延迟（默认1秒）
     *
     * <p>防抖机制：每次收到消息后延迟此时间再保存 ResumeContext，
     * 避免高频消息导致频繁写 MySQL。
     */
    private Duration resumeSaveDelay = Duration.ofSeconds(1);

    /** 是否自动恢复已登录账号（默认 true，服务重启后免扫码） */
    private boolean autoRestore = true;

    /** ILinkClient SDK IO 核心线程数 */
    private int ioCoreThreads = 1;

    /** ILinkClient SDK IO 最大线程数 */
    private int ioMaxThreads = 2;

    /** ILinkClient SDK 调度器线程数 */
    private int schedulerThreads = 1;

    /** ILinkClient SDK 消息队列容量 */
    private int queueCapacity = 100;

    /**
     * 会话加密密钥（AES-256）
     *
     * <p>生产环境应通过 WECHAT_SESSION_SECRET 环境变量提供。
     * 为空时仅用于本地开发，ResumeContext 会以 Base64 明文保存。
     */
    private String sessionSecret = "";
}

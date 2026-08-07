package com.youkeda.assistant.bootstrap.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

/**
 * 微信模块线程池配置
 *
 * <p>提供两个线程池 Bean：
 * <ul>
 *   <li>{@code weChatMessageExecutor} → 消息处理线程池（虚拟线程池）</li>
 *   <li>{@code weChatSessionScheduler} → 会话调度线程池（平台线程池）</li>
 * </ul>
 *
 * @see WeChatClientProperties 配置属性
 * @see com.youkeda.assistant.channel.wechat.client.WeChatMessageDispatcher 使用 weChatMessageExecutor
 * @see com.youkeda.assistant.channel.wechat.client.WeChatClientManager 使用 weChatSessionScheduler
 */
@Configuration
@EnableConfigurationProperties(WeChatClientProperties.class)
public class WeChatExecutorConfig {

    /**
     * 消息处理线程池（虚拟线程池）
     *
     * <p>每个消息处理任务使用一个独立的虚拟线程。
     * 虚拟线程由 JVM 管理，轻量级，可以同时运行大量任务而不会耗尽系统资源。
     *
     * <p>被 WeChatMessageDispatcher 用于执行消息处理任务。
     */
    @Bean(destroyMethod = "close")
    public ExecutorService weChatMessageExecutor() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }

    /**
     * 会话调度线程池（平台线程池，2个核心线程）
     *
     * <p>用于定时任务：
     * <ul>
     *   <li>延迟保存 ResumeContext（防抖检查点）</li>
     *   <li>二维码过期检查</li>
     *   <li>其他定时操作</li>
     * </ul>
     *
     * <p>使用平台线程（非虚拟线程）因为 ScheduledExecutorService 不支持虚拟线程。
     */
    @Bean(destroyMethod = "shutdown")
    public ScheduledExecutorService weChatSessionScheduler() {
        return Executors.newScheduledThreadPool(2,
                Thread.ofPlatform().name("wechat-session-scheduler-", 0).factory());
    }
}

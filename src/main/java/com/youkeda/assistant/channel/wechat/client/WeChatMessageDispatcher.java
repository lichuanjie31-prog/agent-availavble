package com.youkeda.assistant.channel.wechat.client;

import com.youkeda.assistant.bootstrap.config.WeChatClientProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Qualifier;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

/**
 * 微信消息并发控制器（两级并发模型）
 *
 * <p>解决两个问题：
 * <ol>
 *   <li><b>全局并发限制</b>：防止同时处理过多消息导致资源耗尽（默认最多20条并行）</li>
 *   <li><b>会话内串行</b>：保证同一用户的消息按到达顺序处理，避免乱序</li>
 * </ol>
 *
 * <p>并发模型示例：
 * <pre>
 *   全局：最多 20 条消息并行处理 (Semaphore)
 *
 *   用户A消息1 ──→ [处理中]
 *   用户A消息2 ──→ [等待] ──→ [处理中]  (同一会话串行)
 *   用户B消息1 ──→ [处理中]              (不同会话并行)
 *   用户C消息1 ──→ [处理中]              (不同会话并行)
 * </pre>
 *
 * <p>实现原理：
 * <ul>
 *   <li>{@code permits}：Semaphore 信号量，控制全局最大并发数</li>
 *   <li>{@code conversationTails}：每个会话的最后一个 Future，形成串行链</li>
 *   <li>新消息通过 {@code thenRunAsync} 挂在上一个 Future 后面执行</li>
 *   <li>执行完成后释放信号量，并从链中移除</li>
 * </ul>
 *
 * @see WeChatClientManager 通过 submit() 提交消息处理任务
 * @see WeChatClientProperties maxConcurrentMessages 配置最大并发数
 */
@Component
public class WeChatMessageDispatcher {
    private static final Logger log = LoggerFactory.getLogger(WeChatMessageDispatcher.class);

    /** 消息处理线程池（虚拟线程池，每个任务一个虚拟线程） */
    private final ExecutorService executor;

    /** 全局并发信号量（permits = maxConcurrentMessages，默认20） */
    private final Semaphore permits;

    /**
     * 会话尾部 Future 表：conversationKey → 该会话最后一个待执行的 Future
     *
     * <p>通过 CompletableFuture 链实现会话内串行：
     * 新消息的 task 挂在 previous Future 的 thenRunAsync 上，
     * 保证同一会话的消息按提交顺序执行。
     */
    private final Map<String, CompletableFuture<Void>> conversationTails = new ConcurrentHashMap<>();

    public WeChatMessageDispatcher(@Qualifier("weChatMessageExecutor") ExecutorService weChatMessageExecutor,
                                   WeChatClientProperties properties) {
        this.executor = weChatMessageExecutor;
        this.permits = new Semaphore(properties.getMaxConcurrentMessages());
    }

    /**
     * 提交消息处理任务
     *
     * <p>两级并发控制：
     * <ol>
     *   <li>尝试获取信号量（全局并发限制）</li>
     *   <li>将任务挂到会话的 Future 链尾部（会话内串行）</li>
     * </ol>
     *
     * @param conversationKey 会话标识（格式：accountId:userId）
     * @param task            消息处理任务
     * @return true 提交成功，false 全局并发已满（消息被丢弃）
     */
    public boolean submit(String conversationKey, Runnable task) {
        // 1. 全局并发控制：尝试获取信号量
        if (!permits.tryAcquire()) {
            log.warn("微信消息并发已满，暂不接收: conversationKey={}", conversationKey);
            return false;
        }

        // 2. 会话内串行：将任务挂到该会话的 Future 链尾部
        conversationTails.compute(conversationKey, (key, previous) -> {
            // 取上一个 Future 作为基础（首次为 completedFuture(null)）
            CompletableFuture<Void> base = previous == null
                    ? CompletableFuture.completedFuture(null) : previous;
            // 将当前任务挂在上一个 Future 后面异步执行
            CompletableFuture<Void> next = base.handle((ignored, error) -> null)
                    .thenRunAsync(() -> {
                        try {
                            task.run();
                        } finally {
                            // 无论成功失败，都释放全局信号量
                            permits.release();
                        }
                    }, executor);
            // 任务完成后从链中移除（避免内存泄漏）
            next.whenComplete((ignored, error) -> conversationTails.remove(key, next));
            return next;
        });
        return true;
    }
}

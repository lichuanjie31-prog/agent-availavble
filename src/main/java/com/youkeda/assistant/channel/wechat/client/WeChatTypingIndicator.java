package com.youkeda.assistant.channel.wechat.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** 在耗时消息处理期间持续维持微信“正在输入”状态。 */
@Component
public class WeChatTypingIndicator {
    private static final Logger log = LoggerFactory.getLogger(WeChatTypingIndicator.class);

    private final WeChatClientRouter router;
    private final ScheduledExecutorService scheduler;
    private final Duration refreshInterval;

    public WeChatTypingIndicator(
            WeChatClientRouter router,
            @Qualifier("weChatSessionScheduler") ScheduledExecutorService scheduler,
            @Value("${agent.wechat.typing-refresh-interval:4s}") Duration refreshInterval) {
        this.router = router;
        this.scheduler = scheduler;
        this.refreshInterval = refreshInterval;
    }

    /** 立即发送输入状态，并创建定时刷新任务。 */
    public TypingSession begin(String accountId, String userId) {
        AtomicBoolean closed = new AtomicBoolean();
        Runnable refresh = () -> {
            if (closed.get()) return;
            try {
                router.startTyping(accountId, userId);
            } catch (Exception e) {
                log.warn("刷新微信输入状态失败: accountId={}, userId={}, error={}",
                        accountId, userId, e.getMessage());
            }
        };
        refresh.run();
        long intervalMillis = Math.max(1000, refreshInterval.toMillis());
        ScheduledFuture<?> future = scheduler.scheduleAtFixedRate(
                refresh, intervalMillis, intervalMillis, TimeUnit.MILLISECONDS);
        return new TypingSession(() -> {
            if (!closed.compareAndSet(false, true)) return;
            future.cancel(false);
            try {
                router.stopTyping(accountId, userId);
            } catch (Exception e) {
                log.warn("停止微信输入状态失败: accountId={}, userId={}, error={}",
                        accountId, userId, e.getMessage());
            }
        });
    }

    /** 可用于 try-with-resources 的输入状态生命周期句柄。 */
    public static final class TypingSession implements AutoCloseable {
        private final Runnable closeAction;

        private TypingSession(Runnable closeAction) {
            this.closeAction = closeAction;
        }

        @Override
        public void close() {
            closeAction.run();
        }
    }
}

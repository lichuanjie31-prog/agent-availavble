package com.youkeda.assistant.channel.web.task;

import com.youkeda.assistant.channel.web.WebPrincipal;
import com.youkeda.assistant.channel.web.WebResourceAccessException;
import com.youkeda.assistant.channel.web.WebResourceAccessService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 匿名用户消息额度管理。
 *
 * <p>登录用户不受匿名额度限制；匿名用户在发送前原子扣减额度，
 * 额度耗尽后抛出异常并提示登录。
 */
@Service
public class WebUsageService {

    private final int anonymousLimit;
    private final ConcurrentHashMap<String, AtomicInteger> usage = new ConcurrentHashMap<>();

    public WebUsageService(
            @Value("${web.anonymous.max-messages:20}") int anonymousLimit) {
        this.anonymousLimit = anonymousLimit;
    }

    /**
     * 检查并扣减当前用户的消息额度。
     *
     * <p>登录用户直接通过；匿名用户原子扣减后检查是否超限。
     *
     * @throws WebResourceAccessException 额度耗尽时抛出，错误码为 {@code USAGE_EXCEEDED}
     */
    public void checkAndConsume(WebPrincipal principal) {
        if (WebPrincipal.USER.equals(principal.type())) {
            return;
        }
        AtomicInteger counter = usage.computeIfAbsent(principal.ownerId(), k -> new AtomicInteger(0));
        int current = counter.incrementAndGet();
        if (current > anonymousLimit) {
            throw new WebResourceAccessException("USAGE_EXCEEDED",
                    "匿名额度已用完，请登录后继续使用");
        }
    }

    /**
     * 返回当前用户的额度信息。
     *
     * @return 额度快照
     */
    public UsageSnapshot usage(WebPrincipal principal) {
        if (WebPrincipal.USER.equals(principal.type())) {
            return new UsageSnapshot("USER", -1, false);
        }
        AtomicInteger counter = usage.get(principal.ownerId());
        int consumed = counter == null ? 0 : counter.get();
        int remaining = Math.max(0, anonymousLimit - consumed);
        return new UsageSnapshot("ANONYMOUS", remaining, remaining <= 0);
    }

    /** 额度快照。 */
    public record UsageSnapshot(String mode, int remainingMessages, boolean loginRequired) {}
}

package com.youkeda.assistant.channel.wechat.inbound;

import com.youkeda.assistant.channel.wechat.message.model.InboundMessage;
import com.youkeda.assistant.channel.wechat.processor.AgentMessageProcessor;
import com.youkeda.assistant.channel.wechat.session.WeChatIdentityMapper;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** 微信入站执行边界，提供消息去重和有界等待。 */
@Component
public final class WeChatInboundAdapter implements AutoCloseable {
    private final AgentMessageProcessor processor;
    private final WeChatIdentityMapper identityMapper;
    private final Duration timeout;
    private final Duration dedupTtl;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final Map<String, Execution> executions = new ConcurrentHashMap<>();

    @Autowired
    public WeChatInboundAdapter(
            AgentMessageProcessor processor,
            WeChatIdentityMapper identityMapper,
            @Value("${agent.channel.wechat.agent-timeout-seconds:60}") long timeoutSeconds,
            @Value("${agent.channel.wechat.dedup-ttl-seconds:300}") long dedupTtlSeconds) {
        this(processor, identityMapper,
                Duration.ofSeconds(Math.max(1, timeoutSeconds)),
                Duration.ofSeconds(Math.max(1, dedupTtlSeconds)));
    }

    WeChatInboundAdapter(AgentMessageProcessor processor,
                         WeChatIdentityMapper identityMapper,
                         Duration timeout, Duration dedupTtl) {
        this.processor = processor;
        this.identityMapper = identityMapper;
        this.timeout = timeout;
        this.dedupTtl = dedupTtl;
    }

    public AgentResult handle(InboundMessage message) {
        removeExpired();
        String requestId = identityMapper.map(message).requestId();
        Execution execution = executions.computeIfAbsent(requestId, ignored ->
                new Execution(CompletableFuture.supplyAsync(
                        () -> processor.process(message), executor), Instant.now()));
        try {
            return execution.future().get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException error) {
            executions.remove(requestId, execution);
            execution.future().cancel(true);
            return new AgentResult.ErrorResult(AgentResult.ErrorCode.TIMEOUT,
                    "处理超时，请稍后重试。", true);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            return new AgentResult.ErrorResult(AgentResult.ErrorCode.INTERNAL_ERROR,
                    "处理已中断，请稍后重试。", true);
        } catch (ExecutionException error) {
            executions.remove(requestId, execution);
            return new AgentResult.ErrorResult(AgentResult.ErrorCode.INTERNAL_ERROR,
                    "请求处理失败，请稍后重试。", true);
        }
    }

    private void removeExpired() {
        Instant cutoff = Instant.now().minus(dedupTtl);
        executions.entrySet().removeIf(item -> item.getValue().createdAt().isBefore(cutoff));
    }

    @Override
    public void close() {
        executor.close();
    }

    private record Execution(CompletableFuture<AgentResult> future, Instant createdAt) {}
}

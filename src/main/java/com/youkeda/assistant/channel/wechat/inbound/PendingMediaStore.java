package com.youkeda.assistant.channel.wechat.inbound;

import com.youkeda.assistant.platform.agent.model.AgentRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** 按内部会话标识暂存等待文字说明的图片。 */
@Component
public final class PendingMediaStore {
    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();
    private final Duration ttl;
    private final Clock clock;

    @Autowired
    public PendingMediaStore(
            @Value("${agent.channel.wechat.pending-media-ttl-seconds:60}") long ttlSeconds) {
        this(Duration.ofSeconds(Math.max(1, ttlSeconds)), Clock.systemUTC());
    }

    PendingMediaStore(Duration ttl, Clock clock) {
        this.ttl = ttl;
        this.clock = clock;
    }

    public void put(String conversationId, AgentRequest.ImageContent image) {
        entries.put(conversationId, new Entry(image, clock.instant()));
        removeExpired();
    }

    public Optional<AgentRequest.ImageContent> take(String conversationId) {
        Entry entry = entries.remove(conversationId);
        if (entry == null || expired(entry)) return Optional.empty();
        return Optional.of(entry.image());
    }

    private void removeExpired() {
        entries.entrySet().removeIf(item -> expired(item.getValue()));
    }

    private boolean expired(Entry entry) {
        return !clock.instant().isBefore(entry.createdAt().plus(ttl));
    }

    private record Entry(AgentRequest.ImageContent image, Instant createdAt) {}
}

package com.youkeda.assistant.channel.wechat.inbound;

import com.youkeda.assistant.platform.agent.model.AgentRequest;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PendingMediaStoreTest {
    @Test
    void springSelectsConfiguredConstructor() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.register(PendingMediaStore.class);
            context.refresh();

            assertTrue(context.containsBean("pendingMediaStore"));
        }
    }

    @Test
    void keepsMediaIsolatedByConversationAndOverwritesWithNewestImage() {
        MutableClock clock = new MutableClock();
        PendingMediaStore store = new PendingMediaStore(Duration.ofSeconds(30), clock);
        store.put("conversation-a", image("first"));
        store.put("conversation-b", image("other"));
        store.put("conversation-a", image("latest"));

        assertEquals("latest", store.take("conversation-a").orElseThrow().reference());
        assertEquals("other", store.take("conversation-b").orElseThrow().reference());
    }

    @Test
    void removesExpiredMedia() {
        MutableClock clock = new MutableClock();
        PendingMediaStore store = new PendingMediaStore(Duration.ofSeconds(30), clock);
        store.put("conversation-a", image("expired"));
        clock.advance(Duration.ofSeconds(31));
        assertTrue(store.take("conversation-a").isEmpty());
    }

    private static AgentRequest.ImageContent image(String reference) {
        return new AgentRequest.ImageContent("", reference, "image/png");
    }

    private static final class MutableClock extends Clock {
        private Instant instant = Instant.parse("2026-07-30T00:00:00Z");
        void advance(Duration duration) { instant = instant.plus(duration); }
        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return instant; }
    }
}

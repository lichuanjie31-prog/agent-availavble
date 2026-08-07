package com.youkeda.assistant.channel.wechat.client;

import com.youkeda.assistant.bootstrap.config.WeChatClientProperties;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WeChatMessageDispatcherTest {
    @Test
    void preservesOrderWithinOneConversation() throws Exception {
        WeChatClientProperties properties = new WeChatClientProperties();
        properties.setMaxConcurrentMessages(10);
        List<Integer> observed = new CopyOnWriteArrayList<>();
        CountDownLatch completed = new CountDownLatch(3);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            WeChatMessageDispatcher dispatcher = new WeChatMessageDispatcher(executor, properties);
            for (int i = 1; i <= 3; i++) {
                int value = i;
                assertTrue(dispatcher.submit("account:user", () -> {
                    observed.add(value);
                    completed.countDown();
                }));
            }
            assertTrue(completed.await(3, TimeUnit.SECONDS));
        }
        assertEquals(List.of(1, 2, 3), observed);
    }

    @Test
    void allowsDifferentConversationsToRunInParallel() throws Exception {
        WeChatClientProperties properties = new WeChatClientProperties();
        properties.setMaxConcurrentMessages(2);
        CountDownLatch bothStarted = new CountDownLatch(2);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch completed = new CountDownLatch(2);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            WeChatMessageDispatcher dispatcher = new WeChatMessageDispatcher(executor, properties);
            Runnable task = () -> {
                bothStarted.countDown();
                try {
                    release.await();
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                } finally {
                    completed.countDown();
                }
            };
            assertTrue(dispatcher.submit("conversation-a", task));
            assertTrue(dispatcher.submit("conversation-b", task));
            assertTrue(bothStarted.await(1, TimeUnit.SECONDS));
            release.countDown();
            assertTrue(completed.await(1, TimeUnit.SECONDS));
        }
    }
}

package com.youkeda.assistant.channel.wechat.client;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class WeChatTypingIndicatorTest {

    @Test
    void startsRefreshesAndStopsTypingAroundProcessing() throws Exception {
        WeChatClientRouter router = mock(WeChatClientRouter.class);
        ScheduledExecutorService scheduler = mock(ScheduledExecutorService.class);
        ScheduledFuture<?> future = mock(ScheduledFuture.class);
        ArgumentCaptor<Runnable> refreshTask = ArgumentCaptor.forClass(Runnable.class);
        doReturn(future).when(scheduler).scheduleAtFixedRate(refreshTask.capture(),
                org.mockito.ArgumentMatchers.eq(4000L),
                org.mockito.ArgumentMatchers.eq(4000L),
                org.mockito.ArgumentMatchers.eq(TimeUnit.MILLISECONDS));
        WeChatTypingIndicator indicator = new WeChatTypingIndicator(
                router, scheduler, Duration.ofSeconds(4));

        try (var ignored = indicator.begin("account-1", "user-1")) {
            refreshTask.getValue().run();
            verify(router, times(2)).startTyping("account-1", "user-1");
        }

        verify(future).cancel(false);
        verify(router).stopTyping("account-1", "user-1");
    }
}

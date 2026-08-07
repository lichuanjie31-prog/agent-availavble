package com.youkeda.assistant.channel.wechat.inbound;

import com.youkeda.assistant.channel.wechat.message.model.InboundMessage;
import com.youkeda.assistant.channel.wechat.processor.AgentMessageProcessor;
import com.youkeda.assistant.channel.wechat.session.WeChatIdentityMapper;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WeChatInboundAdapterTest {
    @Test
    void springSelectsConfiguredConstructor() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(AgentMessageProcessor.class,
                    () -> mock(AgentMessageProcessor.class));
            context.registerBean(WeChatIdentityMapper.class,
                    () -> new WeChatIdentityMapper("salt"));
            context.register(WeChatInboundAdapter.class);
            context.refresh();

            assertInstanceOf(WeChatInboundAdapter.class,
                    context.getBean(WeChatInboundAdapter.class));
        }
    }

    @Test
    void duplicateMessageIdExecutesOnlyOnce() {
        AgentMessageProcessor processor = mock(AgentMessageProcessor.class);
        InboundMessage message = message(10L);
        when(processor.process(message)).thenReturn(new AgentResult.TextResult("ok"));
        try (var adapter = new WeChatInboundAdapter(processor,
                new WeChatIdentityMapper("salt"), Duration.ofSeconds(1), Duration.ofMinutes(1))) {
            assertEquals("ok", ((AgentResult.TextResult) adapter.handle(message)).text());
            assertEquals("ok", ((AgentResult.TextResult) adapter.handle(message)).text());
        }
        verify(processor, times(1)).process(message);
    }

    @Test
    void timeoutReturnsSafeTypedError() throws Exception {
        AgentMessageProcessor processor = mock(AgentMessageProcessor.class);
        InboundMessage message = message(11L);
        CountDownLatch blocked = new CountDownLatch(1);
        when(processor.process(message)).thenAnswer(ignored -> {
            blocked.await();
            return new AgentResult.TextResult("late");
        });
        var adapter = new WeChatInboundAdapter(processor,
                new WeChatIdentityMapper("salt"), Duration.ofMillis(30), Duration.ofMinutes(1));
        try {
            var error = assertInstanceOf(AgentResult.ErrorResult.class, adapter.handle(message));
            assertEquals(AgentResult.ErrorCode.TIMEOUT, error.code());
        } finally {
            blocked.countDown();
            adapter.close();
        }
    }

    private static InboundMessage message(long id) {
        InboundMessage message = new InboundMessage();
        message.setAccountId("account");
        message.setFromUserId("user");
        message.setMessageId(id);
        message.setType(1);
        message.setText("hello");
        return message;
    }
}

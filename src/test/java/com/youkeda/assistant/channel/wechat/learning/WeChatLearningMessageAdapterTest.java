package com.youkeda.assistant.channel.wechat.learning;

import com.youkeda.assistant.feature.learning.application.runtime.CourseLearningDeliveryStore;
import com.youkeda.assistant.feature.learning.application.runtime.CourseLearningMessageDelivery;
import com.youkeda.assistant.channel.wechat.client.WeChatClientRouter;
import com.youkeda.assistant.feature.learning.domain.LearningMessage;
import com.youkeda.assistant.feature.learning.port.LearningMessagePort;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WeChatLearningMessageAdapterTest {
    @Test
    void sendsNeutralMessageAndMarksDelivery() throws Exception {
        WeChatClientRouter clients = mock(WeChatClientRouter.class);
        CourseLearningDeliveryStore deliveries = mock(CourseLearningDeliveryStore.class);
        Instant now = Instant.parse("2026-07-30T08:00:00Z");
        when(deliveries.prepare(eq("user-1"), eq("study"), eq("key-1"), any()))
                .thenReturn(CourseLearningMessageDelivery.pending(
                        "key-1", "user-1", "study", now));
        var adapter = new WeChatLearningMessageAdapter(clients, deliveries,
                Clock.fixed(now, ZoneOffset.UTC));

        var result = adapter.send(new LearningMessage("user-1",
                LearningMessage.MessageType.REMINDER, "study", "key-1"));

        assertEquals(LearningMessagePort.DeliveryResult.Status.DELIVERED, result.status());
        verify(clients).sendTextToConversation("user-1", "study");
        verify(deliveries).markDelivered("key-1", now);
    }
}

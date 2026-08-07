package com.youkeda.assistant.channel.wechat.learning;

import com.youkeda.assistant.feature.learning.application.runtime.CourseLearningDeliveryStatus;
import com.youkeda.assistant.feature.learning.application.runtime.CourseLearningDeliveryStore;
import com.youkeda.assistant.feature.learning.application.runtime.CourseLearningMessageDelivery;
import com.youkeda.assistant.channel.wechat.client.WeChatClientRouter;
import com.youkeda.assistant.feature.learning.domain.LearningMessage;
import com.youkeda.assistant.feature.learning.port.LearningMessagePort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;

/** WeChat outbound adapter for channel-neutral learning messages. */
@Component
@ConditionalOnProperty(prefix = "agent.loop.course-learning", name = "enabled",
        havingValue = "true")
public final class WeChatLearningMessageAdapter implements LearningMessagePort {
    private final WeChatClientRouter clients;
    private final CourseLearningDeliveryStore deliveries;
    private final Clock clock;

    public WeChatLearningMessageAdapter(WeChatClientRouter clients,
                                        CourseLearningDeliveryStore deliveries,
                                        Clock courseLearningClock) {
        this.clients = clients;
        this.deliveries = deliveries;
        this.clock = courseLearningClock;
    }

    @Override
    public DeliveryResult send(LearningMessage message) {
        CourseLearningMessageDelivery delivery = deliveries.prepare(
                message.recipientId(), message.content(), message.idempotencyKey(),
                Instant.now(clock));
        if (delivery.status() == CourseLearningDeliveryStatus.DELIVERED) {
            return new DeliveryResult(DeliveryResult.Status.ALREADY_DELIVERED, "");
        }
        try {
            clients.sendTextToConversation(delivery.receiver(), delivery.message());
            deliveries.markDelivered(delivery.idempotencyKey(), Instant.now(clock));
            return DeliveryResult.delivered();
        } catch (IOException | IllegalStateException error) {
            deliveries.markFailed(delivery.idempotencyKey(), safe(error), Instant.now(clock));
            return new DeliveryResult(
                    DeliveryResult.Status.TEMPORARILY_UNAVAILABLE, safe(error));
        }
    }

    @Override
    public int retryPending(int limit) {
        int attempted = 0;
        for (CourseLearningMessageDelivery delivery : deliveries.pendingDeliveries()) {
            if (attempted >= Math.max(0, limit)) break;
            send(new LearningMessage(delivery.receiver(), LearningMessage.MessageType.RESULT,
                    delivery.message(), delivery.idempotencyKey()));
            attempted++;
        }
        return attempted;
    }

    private static String safe(Exception error) {
        return error.getMessage() == null ? error.getClass().getSimpleName()
                : error.getMessage();
    }
}

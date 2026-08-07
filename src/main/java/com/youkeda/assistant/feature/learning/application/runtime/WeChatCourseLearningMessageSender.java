package com.youkeda.assistant.feature.learning.application.runtime;

import com.youkeda.assistant.feature.learning.domain.LearningMessage;
import com.youkeda.assistant.feature.learning.port.LearningMessagePort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Compatibility entry for existing course-learning callers.
 *
 * @deprecated use {@link LearningMessagePort}; scheduled callers migrate in phase 6.
 */
@Deprecated
@Component
@ConditionalOnProperty(prefix = "agent.loop.course-learning", name = "enabled",
        havingValue = "true")
public final class WeChatCourseLearningMessageSender
        implements CourseLearningMessageSender {
    private final LearningMessagePort messages;

    public WeChatCourseLearningMessageSender(LearningMessagePort messages) {
        this.messages = messages;
    }

    @Override
    public void send(String conversationKey, String message, String idempotencyKey) {
        var result = messages.send(new LearningMessage(conversationKey,
                LearningMessage.MessageType.RESULT, message, idempotencyKey));
        if (result.status()
                == LearningMessagePort.DeliveryResult.Status.TEMPORARILY_UNAVAILABLE) {
            throw new CourseLearningMessageTemporarilyUnavailableException(result.safeError());
        }
    }

    @Override
    public void retryPendingMessages() {
        messages.retryPending(100);
    }
}

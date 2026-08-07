package com.youkeda.assistant.feature.learning.application.runtime;

/**
 * @deprecated since phase 1 — replaced by
 * {@link com.youkeda.assistant.feature.learning.port.LearningMessagePort}.
 * The WeChat adapter now lives in {@code channel.wechat.learning}.
 */
@Deprecated
public interface CourseLearningMessageSender {

    void send(String accountId, String message, String idempotencyKey);

    default void retryPendingMessages() {
    }
}

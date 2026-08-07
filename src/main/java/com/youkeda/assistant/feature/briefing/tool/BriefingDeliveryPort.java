package com.youkeda.assistant.feature.briefing.tool;

/** Delivers a generated briefing to its originating conversation. */
@FunctionalInterface
public interface BriefingDeliveryPort {

    void deliver(String conversationId, String content) throws Exception;
}

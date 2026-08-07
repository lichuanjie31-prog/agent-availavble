package com.youkeda.assistant.platform.agent.routing;

/** 一次确定性路由的结构化结果。 */
public record IntentDecision(
        String intent,
        String agentId,
        double confidence,
        String reason) {
}

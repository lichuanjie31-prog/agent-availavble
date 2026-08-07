package com.youkeda.assistant.platform.agent.routing;

import com.youkeda.assistant.platform.agent.model.AgentRequest;

import java.util.Optional;

/** 对规则无法高置信度判定的请求执行语义分类。 */
public interface IntentClassifier {
    Optional<IntentDecision> classify(AgentRequest request);
}

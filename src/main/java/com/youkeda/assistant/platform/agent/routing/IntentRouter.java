package com.youkeda.assistant.platform.agent.routing;

import com.youkeda.assistant.platform.agent.model.AgentRequest;

/** 将渠道无关请求分类为平台 Agent 意图。 */
public interface IntentRouter {
    IntentDecision route(AgentRequest request);
}

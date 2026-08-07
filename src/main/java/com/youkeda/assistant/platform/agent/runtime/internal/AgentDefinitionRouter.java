package com.youkeda.assistant.platform.agent.runtime.internal;

import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.runtime.AgentDefinition;
import com.youkeda.assistant.platform.agent.routing.IntentDecision;
import com.youkeda.assistant.platform.agent.routing.IntentRouter;
import org.springframework.stereotype.Component;

/** 将中立请求路由到静态 AgentDefinition。 */
@Component
public final class AgentDefinitionRouter {
    private final IntentRouter intentRouter;
    private final AgentDefinitionCatalog definitions;

    public AgentDefinitionRouter(IntentRouter intentRouter,
                                 AgentDefinitionCatalog definitions) {
        this.intentRouter = intentRouter;
        this.definitions = definitions;
    }

    public AgentDefinition route(AgentRequest request) {
        return definitions.definition(routeDecision(request).agentId());
    }

    public IntentDecision routeDecision(AgentRequest request) {
        return intentRouter.route(request);
    }

    public AgentDefinition definition(IntentDecision decision) {
        return definitions.definition(decision.agentId());
    }
}

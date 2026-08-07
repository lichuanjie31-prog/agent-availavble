package com.youkeda.assistant.platform.agent.workflow.langgraph;

import com.youkeda.assistant.platform.agent.runtime.internal.AgentDefinitionRouter;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import com.youkeda.assistant.platform.agent.runtime.AgentRuntime;
import com.youkeda.assistant.platform.agent.conversation.ConversationStateManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/** AgentGateway 的唯一实现，路由后统一进入 AgentRuntime。 */
@Component
@Primary
public final class AgentWorkflowRouter implements AgentWorkflow {
    private static final Logger log = LoggerFactory.getLogger(AgentWorkflowRouter.class);

    private final AgentDefinitionRouter router;
    private final AgentRuntime runtime;
    private final ConversationStateManager conversations;

    public AgentWorkflowRouter(AgentDefinitionRouter router, AgentRuntime runtime,
                               ConversationStateManager conversations) {
        this.router = router;
        this.runtime = runtime;
        this.conversations = conversations;
    }

    @Override
    public AgentResult execute(AgentRequest request) {
        long startedAt = System.nanoTime();
        var pending = conversations.pendingResume(request);
        long resumeLookupCost = elapsedMillis(startedAt);
        if (pending.isPresent()) {
            var target = pending.get();
            AgentResult result = runtime.resume(target.checkpointId(), target.command(), request.context());
            logTiming(request, resumeLookupCost, 0, 0, startedAt, true);
            return result;
        }
        long routingStartedAt = System.nanoTime();
        var decision = router.routeDecision(request);
        long routerCost = elapsedMillis(routingStartedAt);
        long contextStartedAt = System.nanoTime();
        var attributes = new java.util.LinkedHashMap<>(request.attributes());
        attributes.put("intent", decision.intent());
        attributes.put("intentConfidence", decision.confidence());
        attributes.put("routingReason", decision.reason());
        AgentRequest routed = new AgentRequest(request.requestId(), request.conversationId(),
                request.userId(), request.content(), attributes, request.context());
        var definition = router.definition(decision);
        long contextCost = elapsedMillis(contextStartedAt);
        AgentResult result = runtime.run(definition, routed, routed.context());
        logTiming(request, resumeLookupCost, routerCost, contextCost, startedAt, false);
        return result;
    }

    private static long elapsedMillis(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }

    private static void logTiming(AgentRequest request, long resumeLookupCost, long routerCost,
                                  long contextCost, long startedAt, boolean resumed) {log.info(
                "agent_workflow_timing requestId={} runId={} resumed={} resume_lookup_cost_ms={} "
                        + "router_cost_ms={} context_cost_ms={} total_cost_ms={}",
                request.requestId(), request.context().runId(), resumed, resumeLookupCost,
                routerCost, contextCost, elapsedMillis(startedAt));
    }
}

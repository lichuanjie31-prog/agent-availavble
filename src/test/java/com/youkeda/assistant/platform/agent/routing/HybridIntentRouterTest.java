package com.youkeda.assistant.platform.agent.routing;

import com.youkeda.assistant.feature.learning.studycoach.StudyCoachAgentLoop;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.RunContext;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class HybridIntentRouterTest {
    @Test
    void delegatesImplicitPlanningToSemanticClassifier() {
        IntentClassifier classifier = request -> Optional.of(new IntentDecision(
                "study-coach", StudyCoachAgentLoop.ID, 0.80, "llm-classifier"));
        IntentDecision decision = new HybridIntentRouter(classifier)
                .route(request("我想成为后端架构师，需要怎么规划？"));

        assertEquals("study-coach", decision.intent());
        assertEquals("llm-classifier", decision.reason());
    }

    @Test
    void keepsHighConfidenceRuleWithoutCallingClassifier() {
        boolean[] called = {false};
        IntentClassifier classifier = request -> {
            called[0] = true;
            return Optional.empty();
        };
        IntentDecision decision = new HybridIntentRouter(classifier)
                .route(request("软件工程学习路线"));

        assertEquals("study-coach", decision.intent());
        assertFalse(called[0]);
    }

    private static AgentRequest request(String text) {
        RunContext context = new RunContext("run", "conversation", Instant.now(), Map.of());
        return new AgentRequest(text, "conversation", "user",
                new AgentRequest.TextContent(text), Map.of(), context);
    }
}
